package com.jackljones.trainordrive;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.concurrent.Callable;

import com.jackljones.trainordrive.calculator.CostCalculator;
import com.jackljones.trainordrive.cost.*;
import com.jackljones.trainordrive.fuel.FuelClient;
import com.jackljones.trainordrive.fuel.FuelEstimate;
import com.jackljones.trainordrive.geo.*;

import io.github.cdimascio.dotenv.Dotenv;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(name = "train-or-drive", mixinStandardHelpOptions = true, version = "0.1.0", description = "Is it cheaper to take the train or drive?")
public class App implements Callable<Integer> {

    @Option(names = "--from", required = true, description = "Home postcode")
    String from;

    @Option(names = "--to", required = true, description = "Work postcode")
    String to;

    @Option(names = "--fare", required = true, description = "Return train fare in pounds, e.g. 24.50")
    BigDecimal farePounds;

    @Option(names = "--every", defaultValue = "1/week", description = "How often you commute, e.g. 3/week, 2/month, 1/quarter (default: ${DEFAULT-VALUE})")
    String every;

    @Option(names = "--mpg", defaultValue = "45", description = "Your car's UK MPG (default: ${DEFAULT-VALUE})")
    double mpg;

    @Option(names = "--fuel-price",
            description = "Fuel price in pence per litre, e.g. 139.9 (default: the live average near your home)")
    Double fuelPencePerLitre; // null unless given

    @Option(names = { "--fuel", "--fuel-type" }, defaultValue = "petrol",
            description = "petrol or diesel (or a Fuel Finder code: E10, E5, B7_STANDARD, B7_PREMIUM) (default: ${DEFAULT-VALUE})")
    String fuel;

    @Option(names = "--fuel-radius", defaultValue = "3",
            description = "How far from home to look for fuel prices, in miles (default: ${DEFAULT-VALUE})")
    double fuelRadiusMiles;

    @Option(names = "--parking", defaultValue = "0", description = "Parking at work per day, in pounds")
    BigDecimal parkingPounds;

    @Option(names = "--station-parking", defaultValue = "0", description = "Station parking per day, in pounds")
    BigDecimal stationParkingPounds;

    @Option(names = "--railcard", description = "Check whether a railcard is worth it: 16-17, 16-25, 26-30, senior, veterans or disabled")
    String railcard;

    @Option(names = { "--before-10am",
            "--before-ten-am" }, description = "Your train leaves before 10am on a weekday (some railcards have a £12 minimum fare then)")
    boolean beforeTenAm;

    PostcodeClient postcodeClient;

    public App() {
        this.postcodeClient = new PostcodeClient();
    }

    public static void main(String[] args) {
        System.exit(new CommandLine(new App()).execute(args));
    }

    @Override
    public Integer call() throws InterruptedException {
        var env = Dotenv.configure().ignoreIfMissing().load();

        var apiKey = env.get("ORS_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            System.err.println("ORS_API_KEY is missing. Copy .env.example to .env and add your OpenRouteService key.");
            return 1;
        }

        try {
            var routeClient = new RouteClient(apiKey);
            var frequency = Frequency.parse(every);

            // Read the railcard before any network calls, so a typo fails straight away
            Railcard card = (railcard == null || railcard.isBlank()) ? null : Railcard.fromString(railcard);
            String fuelType = fuelTypeCode(fuel);

            var fromCoordinates = postcodeClient.lookup(from);
            var toCoordinates = postcodeClient.lookup(to);

            // Routes can differ each way (one-way streets, motorway junctions)
            var routeThere = routeClient.route(fromCoordinates, toCoordinates);
            var routeBack = routeClient.route(toCoordinates, fromCoordinates);
            
            // Use the price given, or look up the live average near home
            double pencePerLitre;
            String fuelSource;
            if (fuelPencePerLitre != null) {
                pencePerLitre = fuelPencePerLitre;
                fuelSource = "from --fuel-price";
            } else {
                var clientId = env.get("FUEL_FINDER_CLIENT_ID");
                var clientSecret = env.get("FUEL_FINDER_CLIENT_SECRET");
                if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
                    System.err.println("Give a fuel price with --fuel-price, or add FUEL_FINDER_CLIENT_ID and "
                            + "FUEL_FINDER_CLIENT_SECRET to .env to use live prices.");
                    return 1;
                }

                System.err.println("Checking fuel prices near " + cleanPostcode(from) + "...");
                var estimate = new FuelClient(clientId, clientSecret).averageNear(fromCoordinates, fuelRadiusMiles, fuelType);
                if (estimate.isEmpty()) {
                    System.err.printf(Locale.UK, "No open stations selling %s within %.0f miles of %s. "
                            + "Try a bigger --fuel-radius, or give a price with --fuel-price.%n",
                            fuelType, fuelRadiusMiles, cleanPostcode(from));
                    return 1;
                }
                pencePerLitre = estimate.get().pencePerLitre();
                fuelSource = describeEstimate(estimate.get(), fuelType);
            }

            var carCommute = new CarCommute(routeThere.miles(), routeBack.miles(), mpg,
                    pencePerLitre, toPence(parkingPounds), 0);

            var trainCommute = new TrainCommute(toPence(farePounds), toPence(stationParkingPounds));

            var carCostPerDay = CostCalculator.carCostPerDayPence(carCommute);
            var trainCostPerDay = CostCalculator.trainCostPerDayPence(trainCommute);

            var carCostPerYear = CostCalculator.yearlyCostPence(carCostPerDay, frequency);
            var trainCostPerYear = CostCalculator.yearlyCostPence(trainCostPerDay, frequency);

            System.out.println(report(from, to, routeThere, routeBack, frequency, pencePerLitre, fuelSource,
                    carCostPerDay, trainCostPerDay, carCostPerYear, trainCostPerYear));

            if (card != null) {
                System.out.println();
                System.out.println(railcardReport(toPence(farePounds), card, beforeTenAm, frequency));
            }

            return 0;
        } catch (IOException | IllegalArgumentException e) {
            // The clients and records already write helpful messages, so show those
            // instead of a stack trace
            System.err.println(e.getMessage());
            return 1;
        }
    }

    // £24.50 → 2450p, exactly, with no floating-point rounding
    static long toPence(BigDecimal pounds) {
        return pounds.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
    }

    // 2450 → "£24.50", 450800 → "£4,508.00", -480 → "-£4.80"
    static String toPounds(long pence) {
        var pounds = String.format(Locale.UK, "£%,.2f", BigDecimal.valueOf(Math.abs(pence), 2));
        return pence < 0 ? "-" + pounds : pounds;
    }

    // Builds the whole report as one string, so it can be tested without capturing
    // System.out
    static String report(String from, String to, Route there, Route back, Frequency frequency,
            double pencePerLitre, String fuelSource,
            long carPerTrip, long trainPerTrip, long carPerYear, long trainPerYear) {

        var lines = new StringBuilder();
        lines.append(String.format("%s → %s%n", cleanPostcode(from), cleanPostcode(to)));
        lines.append(String.format(Locale.UK, "%-11s%.1f miles there, %.1f back (%s there, %s back)%n",
                "Route", there.miles(), back.miles(), minutes(there.minutes()), minutes(back.minutes())));
        lines.append(String.format(Locale.UK, "%-11s%.1fp a litre (%s)%n", "Fuel", pencePerLitre, fuelSource));
        lines.append(String.format("%-11s%s, so %d trips a year%n%n",
                "Commute", frequency.describe(), frequency.tripsPerYear()));

        lines.append(
                String.format("%-11sCar %-12sTrain %s%n", "Per trip", toPounds(carPerTrip), toPounds(trainPerTrip)));
        lines.append(
                String.format("%-11sCar %-12sTrain %s%n%n", "Per year", toPounds(carPerYear), toPounds(trainPerYear)));

        if (carPerYear < trainPerYear) {
            lines.append("Car is cheaper by ").append(toPounds(trainPerYear - carPerYear)).append(" a year");
        } else if (trainPerYear < carPerYear) {
            lines.append("Train is cheaper by ").append(toPounds(carPerYear - trainPerYear)).append(" a year");
        } else {
            lines.append("Car and train cost the same");
        }

        return lines.toString();
    }

    // The "is a railcard worth it?" section, also built as one string for testing
    static String railcardReport(long farePence, Railcard card, boolean beforeTenAm, Frequency frequency) {
        long discounted = card.discountedFarePence(farePence, beforeTenAm);
        long savingPerTrip = farePence - discounted;
        var payBack = CostCalculator.tripsToPayBack(farePence, card, beforeTenAm);
        long savingPerYear = CostCalculator.railcardSavingPerYearPence(farePence, card, beforeTenAm, frequency);

        var lines = new StringBuilder();
        lines.append(String.format("With a %s (%s a year)%n", card.label(), toPounds(card.pricePence())));

        if (payBack.isEmpty()) {
            lines.append(String.format("%-11s%s, with no discount", "Fare", toPounds(farePence)));
            if (beforeTenAm && card.minimumFareBefore10amPence() > 0) {
                lines.append(String.format(" (the %s minimum fare before 10am)",
                        toPounds(card.minimumFareBefore10amPence())));
            }
            lines.append(String.format("%n%-11sNot worth it: it would never pay for itself on this fare", "Verdict"));
            return lines.toString();
        }

        lines.append(String.format("%-11s%s instead of %s, saving %s a trip%n",
                "Fare", toPounds(discounted), toPounds(farePence), toPounds(savingPerTrip)));
        if (beforeTenAm && discounted == card.minimumFareBefore10amPence()) {
            lines.append(String.format("%-11sheld at the %s minimum fare before 10am%n", "", toPounds(discounted)));
        }
        lines.append(String.format("%-11safter %d trips (you make %d a year)%n",
                "Pays back", payBack.getAsInt(), frequency.tripsPerYear()));

        if (savingPerYear > 0) {
            lines.append(String.format("%-11sWorth it: saves %s a year after paying for the card",
                    "Verdict", toPounds(savingPerYear)));
        } else if (savingPerYear < 0) {
            lines.append(String.format("%-11sNot worth it: you'd lose %s a year",
                    "Verdict", toPounds(-savingPerYear)));
        } else {
            lines.append(String.format("%-11sBreaks even: it saves exactly what it costs", "Verdict"));
        }

        return lines.toString();
    }

    // "petrol" → "E10", "diesel" → "B7_STANDARD"; Fuel Finder's own codes are accepted too
    static String fuelTypeCode(String fuel) {
        if (fuel == null || fuel.isBlank()) {
            return "E10";
        }
        return switch (fuel.trim().toUpperCase(Locale.ROOT)) {
            case "PETROL", "UNLEADED", "E10" -> "E10";
            case "SUPER", "E5" -> "E5";
            case "DIESEL", "B7", "B7_STANDARD" -> "B7_STANDARD";
            case "PREMIUM-DIESEL", "B7_PREMIUM" -> "B7_PREMIUM";
            default -> throw new IllegalArgumentException("Unknown fuel \"" + fuel.trim()
                    + "\": use petrol or diesel (or E10, E5, B7_STANDARD, B7_PREMIUM)");
        };
    }

    // "average E10 price at 3 stations within 3 miles"
    static String describeEstimate(FuelEstimate estimate, String fuelType) {
        return String.format(Locale.UK, "average %s price at %d %s within %s %s",
                fuelType, estimate.stations(), estimate.stations() == 1 ? "station" : "stations",
                BigDecimal.valueOf(estimate.radiusMiles()).stripTrailingZeros().toPlainString(),
                estimate.radiusMiles() == 1 ? "mile" : "miles");
    }

    // " sw1a 1aa " → "SW1A 1AA"
    private static String cleanPostcode(String postcode) {
        return postcode.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    // 3.08 → "3 min", 75.4 → "1 hr 15 min"
    static String minutes(double minutes) {
        long rounded = Math.max(1, Math.round(minutes));
        if (rounded < 60) {
            return rounded + " min";
        }
        long hours = rounded / 60;
        long rest = rounded % 60;
        return rest == 0 ? hours + " hr" : hours + " hr " + rest + " min";
    }
}