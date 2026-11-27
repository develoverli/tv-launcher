package lol.develover.tvlauncher;

import android.content.Context;
import android.content.res.Resources;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Fills a time, AM/PM suffix, date and optional greeting. Call {@link #update()} every minute. */
final class ClockText {

    private static final int NOON = 12;

    private final Context context;
    private final TextView time;
    private final TextView suffix;
    private final TextView date;
    @Nullable
    private final TextView greeting;
    private final Locale dateLocale;

    ClockText(Context context, TextView time, TextView suffix, TextView date, @Nullable TextView greeting) {
        this.context = context;
        this.time = time;
        this.suffix = suffix;
        this.date = date;
        this.greeting = greeting;
        this.dateLocale = Locale.forLanguageTag(context.getString(R.string.date_locale));
    }

    void update() {
        Resources res = context.getResources();
        Calendar calendar = Calendar.getInstance();
        Date now = calendar.getTime();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        boolean is24 = DateFormat.is24HourFormat(context);

        String pattern = res.getString(is24 ? R.string.time_pattern_24 : R.string.time_pattern_12);
        time.setText(new SimpleDateFormat(pattern, dateLocale).format(now));
        suffix.setVisibility(is24 ? View.GONE : View.VISIBLE);
        suffix.setText(hour < NOON ? R.string.time_am : R.string.time_pm);
        date.setText(new SimpleDateFormat(res.getString(R.string.date_pattern), dateLocale).format(now));

        if (greeting != null) {
            greeting.setText(greetingFor(res, hour));
        }
    }

    private static int greetingFor(Resources res, int hour) {
        if (hour >= res.getInteger(R.integer.morning_starts) && hour < res.getInteger(R.integer.afternoon_starts)) {
            return R.string.greeting_morning;
        }
        if (hour >= res.getInteger(R.integer.afternoon_starts) && hour < res.getInteger(R.integer.evening_starts)) {
            return R.string.greeting_afternoon;
        }
        return R.string.greeting_evening;
    }
}
