package pl.javademy.client.learning.sm2;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Stan powtórek jednej fiszki w algorytmie SM-2. Rekord jest niezmienny:
 * każda ocena tworzy nowy stan przez {@link Sm2Scheduler#review}.
 *
 * @param easiness       współczynnik łatwości (E-Factor), co najmniej {@value Sm2Scheduler#MIN_EASINESS}
 * @param repetitions    liczba kolejnych poprawnych powtórek od ostatniego zapomnienia
 * @param intervalDays   ostatnio wyznaczony odstęp w dniach (0 dla nowej karty)
 * @param dueDate        dzień, od którego karta jest do powtórki
 * @param lastReviewDate dzień ostatniej oceny albo {@code null}, jeśli karta nie była oceniana
 */
public record Sm2State(double easiness, int repetitions, int intervalDays, LocalDate dueDate, LocalDate lastReviewDate)
{
    /**
     * Sprawdza poprawność pól stanu.
     *
     * @throws IllegalArgumentException gdy współczynnik łatwości jest mniejszy od minimum
     *                                  albo liczby są ujemne
     * @throws NullPointerException     gdy {@code dueDate} jest {@code null}
     */
    public Sm2State
    {
        Objects.requireNonNull(dueDate, "dueDate");
        if (Double.isNaN(easiness) || easiness < Sm2Scheduler.MIN_EASINESS)
            throw new IllegalArgumentException("Współczynnik łatwości poniżej minimum: " + easiness);
        if (repetitions < 0) throw new IllegalArgumentException("Ujemna liczba powtórek: " + repetitions);
        if (intervalDays < 0) throw new IllegalArgumentException("Ujemny odstęp: " + intervalDays);
    }

    /**
     * Tworzy stan nowej fiszki: współczynnik łatwości 2,5, brak powtórek i termin na dziś.
     *
     * @param today bieżąca data
     * @return stan nowej fiszki
     */
    public static Sm2State newCard(LocalDate today)
    {
        return new Sm2State(Sm2Scheduler.INITIAL_EASINESS, 0, 0, today, null);
    }

    /**
     * Sprawdza, czy fiszka jest do powtórki w podanym dniu.
     *
     * @param today bieżąca data
     * @return {@code true}, gdy termin przypada dziś albo już minął
     */
    public boolean isDue(LocalDate today)
    {
        return !dueDate.isAfter(today);
    }
}
