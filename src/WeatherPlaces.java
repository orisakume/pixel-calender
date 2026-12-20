package app.pixelcalender;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.*;

final class WeatherPlaces {
    static final class City {
        final String name, subdivision, latitude, longitude;
        final long population;
        City(String[] fields) {
            name = fields[1];
            subdivision = fields[2];
            latitude = fields[3];
            longitude = fields[4];
            population = Long.parseLong(fields[5]);
        }
    }

    final Map<String, List<City>> countries = new HashMap<>();
    private final Map<String, String> regions = new HashMap<>();

    WeatherPlaces(Context context) throws IOException {
        try (BufferedReader input = new BufferedReader(new InputStreamReader(
                context.getAssets().open("weather-regions.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = input.readLine()) != null) {
                String[] fields = line.split("\t", 2);
                if (fields.length == 2) regions.put(fields[0], fields[1]);
            }
        }
        try (BufferedReader input = new BufferedReader(new InputStreamReader(
                context.getAssets().open("weather-cities.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = input.readLine()) != null) {
                String[] fields = line.split("\t", -1);
                if (fields.length == 6) countries.computeIfAbsent(fields[0], code -> new ArrayList<>()).add(new City(fields));
            }
        }
    }

    String region(String country, String subdivision) {
        if (subdivision.isEmpty() || subdivision.equals("00")) return "Other locations";
        return regions.getOrDefault(country + "." + subdivision, "Region " + subdivision);
    }

    List<String> codes(Locale locale) {
        List<String> codes = new ArrayList<>(countries.keySet());
        Collator order = Collator.getInstance(locale);
        codes.sort(Comparator.comparing(code -> country(code, locale), order));
        return codes;
    }

    static String country(String code, Locale display) {
        return new Locale("", code).getDisplayCountry(display);
    }
}