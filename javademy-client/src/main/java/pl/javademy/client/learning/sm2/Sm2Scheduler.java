package pl.javademy.client.learning.sm2;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Planowanie powtórek fiszek algorytmem SM-2 (P. Woźniak, 1990).
 * <p>
 * Reguły zgodne z opisem oryginalnym:
 * <ul>
 *     <li>nowa karta ma współczynnik łatwości EF = 2,5,</li>
 *     <li>po odpowiedzi o jakości q ≥ 3 EF zmienia się według
 *         {@code EF' = EF + (0,1 − (5 − q)(0,08 + (5 − q)·0,02))}, ale nie spada poniżej 1,3,</li>
 *     <li>kolejne odstępy wynoszą 1 dzień, 6 dni, a potem {@code I(n) = I(n−1)·EF'}
 *         zaokrąglone w górę do pełnych dni,</li>
 *     <li>po odpowiedzi o jakości q &lt; 3 powtórki zaczynają się od nowa (odstęp 1 dzień),
 *         a EF się nie zmienia,</li>
 *     <li>w tej samej sesji karty z oceną q &lt; 4 wracają ponownie ({@link #repeatInSession(int)}).</li>
 * </ul>
 * Odstęp jest liczony od dnia oceny, a nie od dawnego terminu, więc spóźniona powtórka
 * nie skraca kolejnego odstępu. Odstęp jest ograniczony do {@value #MAX_INTERVAL_DAYS} dni.
 */
public final class Sm2Scheduler
{
    /** Początkowy współczynnik łatwości nowej karty. */
    public static final double INITIAL_EASINESS = 2.5;

    /** Minimalny współczynnik łatwości. */
    public static final double MIN_EASINESS = 1.3;

    /** Odstęp po pierwszej poprawnej powtórce (w dniach). */
    public static final int FIRST_INTERVAL = 1;

    /** Odstęp po drugiej poprawnej powtórce (w dniach). */
    public static final int SECOND_INTERVAL = 6;

    /** Górny limit odstępu (100 lat), chroniący przed przepełnieniem przy bardzo wielu powtórkach. */
    public static final int MAX_INTERVAL_DAYS = 36_500;

    /** Najniższa jakość odpowiedzi uznawana za zapamiętanie. */
    public static final int PASSING_QUALITY = 3;

    /**
     * Tolerancja błędu zmiennoprzecinkowego przy zaokrąglaniu w górę, żeby np. 15,000000000000002
     * nie dawało 16 dni.
     */
    private static final double ROUNDING_TOLERANCE = 1e-9;

    private Sm2Scheduler() {}

    /**
     * Wylicza nowy współczynnik łatwości po odpowiedzi o jakości {@code quality}.
     *
     * @param easiness bieżący współczynnik łatwości
     * @param quality  jakość odpowiedzi 0–5
     * @return nowy współczynnik, nie mniejszy niż {@value #MIN_EASINESS}
     * @throws IllegalArgumentException gdy jakość jest spoza 0–5
     */
    public static double nextEasiness(double easiness, int quality)
    {
        requireQuality(quality);
        int miss = 5 - quality;
        double next = easiness + (0.1 - miss * (0.08 + miss * 0.02));
        return Math.max(MIN_EASINESS, next);
    }

    /**
     * Wyznacza stan fiszki po ocenie odpowiedzi.
     *
     * @param state   stan przed oceną
     * @param quality jakość odpowiedzi 0–5
     * @param today   dzień oceny
     * @return nowy stan fiszki
     * @throws IllegalArgumentException gdy jakość jest spoza 0–5
     * @throws NullPointerException     gdy stan albo data są {@code null}
     */
    public static Sm2State review(Sm2State state, int quality, LocalDate today)
    {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(today, "today");
        requireQuality(quality);

        if (quality < PASSING_QUALITY)
            return new Sm2State(state.easiness(), 0, FIRST_INTERVAL, today.plusDays(FIRST_INTERVAL), today);

        double easiness = nextEasiness(state.easiness(), quality);
        int repetitions = state.repetitions() + 1;
        int interval = switch (repetitions) {
            case 1 -> FIRST_INTERVAL;
            case 2 -> SECOND_INTERVAL;
            default -> grow(state.intervalDays(), easiness);
        };
        return new Sm2State(easiness, repetitions, interval, today.plusDays(interval), today);
    }

    /**
     * Wyznacza stan fiszki po ocenie jednym z przycisków.
     *
     * @param state stan przed oceną
     * @param grade ocena ucznia
     * @param today dzień oceny
     * @return nowy stan fiszki
     */
    public static Sm2State review(Sm2State state, FlashcardGrade grade, LocalDate today)
    {
        Objects.requireNonNull(grade, "grade");
        return review(state, grade.quality(), today);
    }

    /**
     * Ustawia termin fiszki najpóźniej na dziś, bez zmiany pozostałych pól.
     * Używane, gdy silnik analizy błędów wykryje słaby punkt w pojęciu, którego dotyczy fiszka.
     *
     * @param state stan fiszki
     * @param today bieżąca data
     * @return stan z terminem nie późniejszym niż dziś
     */
    public static Sm2State dueToday(Sm2State state, LocalDate today)
    {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(today, "today");
        if (state.isDue(today)) return state;
        return new Sm2State(state.easiness(), state.repetitions(), state.intervalDays(), today, state.lastReviewDate());
    }

    /**
     * Mówi, czy kartę trzeba powtórzyć jeszcze w tej samej sesji.
     *
     * @param quality jakość ostatniej odpowiedzi 0–5
     * @return {@code true} dla jakości poniżej 4
     */
    public static boolean repeatInSession(int quality)
    {
        requireQuality(quality);
        return quality < 4;
    }

    private static int grow(int previousInterval, double easiness)
    {
        double next = Math.ceil(Math.max(previousInterval, SECOND_INTERVAL) * easiness - ROUNDING_TOLERANCE);
        return (int) Math.min(MAX_INTERVAL_DAYS, next);
    }

    private static void requireQuality(int quality)
    {
        if (quality < 0 || quality > 5) throw new IllegalArgumentException("Jakość odpowiedzi poza zakresem 0–5: " + quality);
    }
}
