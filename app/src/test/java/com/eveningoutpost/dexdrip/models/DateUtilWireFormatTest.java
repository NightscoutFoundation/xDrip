package com.eveningoutpost.dexdrip.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(Parameterized.class)
public class DateUtilWireFormatTest {

    @Parameterized.Parameters(name = "{0}")
    public static String[] locales() {
        return new String[]{"en-US", "fa-IR", "ar-EG"};
    }

    private final Locale locale;

    public DateUtilWireFormatTest(String languageTag) {
        locale = Locale.forLanguageTag(languageTag);
    }

    @Test
    public void wireTimestampsUseAsciiDigits() {
        final Locale originalLocale = Locale.getDefault(Locale.Category.FORMAT);
        final TimeZone originalZone = TimeZone.getDefault();
        try {
            Locale.setDefault(Locale.Category.FORMAT, locale);
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tehran"));
            final Date date = Date.from(Instant.parse("2024-12-18T09:59:05.123Z"));
            final String utc = "2024-12-18T09:59:05Z";

            assertEquals(utc, DateUtil.toISOString(date));
            assertEquals(utc, DateUtil.toISOString(date.getTime()));
            assertEquals(utc, DateUtil.toISOString(date, null, TimeZone.getTimeZone("UTC")));
            assertEquals("2024-12-18T13:29:05.123+0330", DateUtil.toNightscoutFormat(date.getTime()));

            // What Nightscout receives must name the same instant, in ASCII,
            // whatever the phone language.
            final String wire = DateUtil.toISOString(date.getTime());
            assertTrue(wire, wire.chars().allMatch(c -> c < 128));
            assertEquals(Instant.parse("2024-12-18T09:59:05Z"), Instant.parse(wire));
        } finally {
            TimeZone.setDefault(originalZone);
            Locale.setDefault(Locale.Category.FORMAT, originalLocale);
        }
    }

    @Test
    public void customPatternKeepsLocaleAndExplicitTimeZone() {
        final Locale originalLocale = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, locale);
            final Date date = Date.from(Instant.parse("2024-12-18T09:59:05Z"));
            final String pattern = "dd MMM yyyy HH:mm";
            final TimeZone zone = TimeZone.getTimeZone("GMT-04:00");
            final SimpleDateFormat expected = new SimpleDateFormat(pattern, locale);
            expected.setTimeZone(zone);

            assertEquals(expected.format(date), DateUtil.toISOString(date, pattern, zone));
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, originalLocale);
        }
    }
}
