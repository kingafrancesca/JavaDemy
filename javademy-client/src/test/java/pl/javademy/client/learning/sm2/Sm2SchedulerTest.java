package pl.javademy.client.learning.sm2;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Testy algorytmu SM-2: {@link Sm2Scheduler}, {@link Sm2State} i {@link FlashcardGrade}. */
class Sm2SchedulerTest
{
    private static final LocalDate DAY = LocalDate.of(2026, 12, 14);
    private static final double EPS = 1e-9;

    private static List<Integer> intervals(Sm2State start, int quality, int reviews)
    {
        List<Integer> result = new ArrayList<>();
        Sm2State s = start;
        LocalDate today = DAY;
        for (int i = 0; i < reviews; i++) {
            s = Sm2Scheduler.review(s, quality, today);
            result.add(s.intervalDays());
            today = s.dueDate();
        }
        return result;
    }

    @Test
    @DisplayName("Nowa karta: EF 2,5, zero powtórek, zero dni odstępu, termin dziś, brak oceny")
    void newCardDefaults()
    {
        Sm2State s = Sm2State.newCard(DAY);
        assertEquals(2.5, s.easiness(), EPS);
        assertEquals(0, s.repetitions());
        assertEquals(0, s.intervalDays());
        assertEquals(DAY, s.dueDate());
        assertNull(s.lastReviewDate());
        assertTrue(s.isDue(DAY));
    }

    @ParameterizedTest(name = "q={0} → EF {1}")
    @CsvSource({"5, 2.60", "4, 2.50", "3, 2.36", "2, 2.18", "1, 1.96", "0, 1.70"})
    @DisplayName("Wzór na EF daje wartości z opisu SM-2 dla EF = 2,5")
    void easinessFormula(int quality, double expected)
    {
        assertEquals(expected, Sm2Scheduler.nextEasiness(2.5, quality), EPS);
    }

    @Test
    @DisplayName("EF nie spada poniżej 1,3")
    void easinessFloor()
    {
        assertEquals(1.3, Sm2Scheduler.nextEasiness(1.3, 3), EPS);
        assertEquals(1.3, Sm2Scheduler.nextEasiness(1.35, 0), EPS);
        Sm2State s = Sm2State.newCard(DAY);
        for (int i = 0; i < 30; i++) s = Sm2Scheduler.review(s, 3, DAY);
        assertEquals(1.3, s.easiness(), EPS);
    }

    @Test
    @DisplayName("q = 4 przy EF 2,5: odstępy 1, 6, 15, 38, 95, 238 (zaokrąglenie w górę)")
    void intervalSequenceForQuality4()
    {
        assertEquals(List.of(1, 6, 15, 38, 95, 238), intervals(Sm2State.newCard(DAY), 4, 6));
    }

    @Test
    @DisplayName("q = 5: EF rośnie o 0,1 i od trzeciej powtórki wydłuża odstępy")
    void quality5GrowsFaster()
    {
        Sm2State s = Sm2State.newCard(DAY);
        s = Sm2Scheduler.review(s, 5, DAY);
        assertEquals(2.6, s.easiness(), EPS);
        assertEquals(1, s.intervalDays());
        s = Sm2Scheduler.review(s, 5, DAY);
        assertEquals(2.7, s.easiness(), EPS);
        assertEquals(6, s.intervalDays());
        s = Sm2Scheduler.review(s, 5, DAY);
        assertEquals(2.8, s.easiness(), EPS);
        assertEquals(17, s.intervalDays());
    }

    @Test
    @DisplayName("Odstęp jest zaokrąglany w górę, a nie do najbliższej liczby")
    void intervalIsRoundedUp()
    {
        Sm2State s = new Sm2State(2.1, 2, 6, DAY, DAY);
        Sm2State next = Sm2Scheduler.review(s, 4, DAY);
        assertEquals(13, next.intervalDays());
    }

    @Test
    @DisplayName("Błąd zmiennoprzecinkowy nie dodaje dnia: 10 · 2,3000000000000003 daje 23")
    void floatingPointNoiseDoesNotAddDay()
    {
        double noisyEasiness = 0.1 * 23;
        assertTrue(10 * noisyEasiness > 23.0);
        Sm2State s = new Sm2State(noisyEasiness, 3, 10, DAY, DAY);
        assertEquals(23, Sm2Scheduler.review(s, 4, DAY).intervalDays());
    }

    @Test
    @DisplayName("q = 3: EF spada o 0,14, ale odstęp nadal rośnie")
    void quality3LowersEasiness()
    {
        Sm2State s = new Sm2State(2.5, 2, 6, DAY, DAY);
        Sm2State next = Sm2Scheduler.review(s, 3, DAY);
        assertEquals(2.36, next.easiness(), EPS);
        assertEquals(3, next.repetitions());
        assertEquals(15, next.intervalDays());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    @DisplayName("q < 3: powtórki od nowa, odstęp 1 dzień, EF bez zmian")
    void failedRecallResets(int quality)
    {
        Sm2State s = new Sm2State(2.2, 5, 120, DAY, DAY.minusDays(120));
        Sm2State next = Sm2Scheduler.review(s, quality, DAY);
        assertEquals(0, next.repetitions());
        assertEquals(1, next.intervalDays());
        assertEquals(2.2, next.easiness(), EPS);
        assertEquals(DAY.plusDays(1), next.dueDate());
        assertEquals(DAY, next.lastReviewDate());
    }

    @Test
    @DisplayName("Po zapomnieniu ciąg odstępów zaczyna się od 1 i 6")
    void sequenceRestartsAfterLapse()
    {
        Sm2State s = Sm2State.newCard(DAY);
        for (int i = 0; i < 4; i++) s = Sm2Scheduler.review(s, 4, DAY);
        s = Sm2Scheduler.review(s, 1, DAY);
        assertEquals(List.of(1, 6, 15), intervals(s, 4, 3));
    }

    @Test
    @DisplayName("Termin to dzień oceny plus odstęp, także przy spóźnionej powtórce")
    void dueDateCountsFromReviewDay()
    {
        Sm2State s = new Sm2State(2.5, 2, 6, DAY.minusDays(10), DAY.minusDays(16));
        Sm2State next = Sm2Scheduler.review(s, 4, DAY);
        assertEquals(DAY.plusDays(next.intervalDays()), next.dueDate());
        assertEquals(DAY, next.lastReviewDate());
    }

    @Test
    @DisplayName("Ocena nie zmienia poprzedniego stanu (rekord niezmienny)")
    void reviewDoesNotMutate()
    {
        Sm2State before = Sm2State.newCard(DAY);
        Sm2Scheduler.review(before, 5, DAY);
        assertEquals(Sm2State.newCard(DAY), before);
    }

    @Test
    @DisplayName("Ta sama historia ocen zawsze daje ten sam stan")
    void deterministic()
    {
        int[] grades = {5, 4, 1, 3, 5, 4, 2, 5};
        Sm2State a = Sm2State.newCard(DAY), b = Sm2State.newCard(DAY);
        LocalDate t = DAY;
        for (int q : grades) {
            a = Sm2Scheduler.review(a, q, t);
            b = Sm2Scheduler.review(b, q, t);
            t = a.dueDate();
        }
        assertEquals(a, b);
    }

    @Test
    @DisplayName("Odstęp nie przekracza limitu i nie przepełnia się przy setkach powtórek")
    void intervalIsCapped()
    {
        Sm2State s = Sm2State.newCard(DAY);
        for (int i = 0; i < 500; i++) s = Sm2Scheduler.review(s, 5, DAY);
        assertEquals(Sm2Scheduler.MAX_INTERVAL_DAYS, s.intervalDays());
        assertTrue(s.dueDate().isAfter(DAY));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 6, 100, Integer.MIN_VALUE})
    @DisplayName("Jakość spoza 0–5 jest odrzucana")
    void invalidQualityIsRejected(int quality)
    {
        Sm2State s = Sm2State.newCard(DAY);
        assertThrows(IllegalArgumentException.class, () -> Sm2Scheduler.review(s, quality, DAY));
        assertThrows(IllegalArgumentException.class, () -> Sm2Scheduler.nextEasiness(2.5, quality));
        assertThrows(IllegalArgumentException.class, () -> Sm2Scheduler.repeatInSession(quality));
    }

    @Test
    @DisplayName("null jako stan, data albo ocena jest odrzucany")
    void nullsAreRejected()
    {
        Sm2State s = Sm2State.newCard(DAY);
        assertThrows(NullPointerException.class, () -> Sm2Scheduler.review(null, 4, DAY));
        assertThrows(NullPointerException.class, () -> Sm2Scheduler.review(s, 4, null));
        assertThrows(NullPointerException.class, () -> Sm2Scheduler.review(s, (FlashcardGrade) null, DAY));
        assertThrows(NullPointerException.class, () -> Sm2Scheduler.dueToday(null, DAY));
        assertThrows(NullPointerException.class, () -> Sm2Scheduler.dueToday(s, null));
    }

    @Test
    @DisplayName("Sm2State odrzuca EF poniżej 1,3, NaN, ujemne liczby i brak terminu")
    void stateValidation()
    {
        assertThrows(IllegalArgumentException.class, () -> new Sm2State(1.29, 0, 0, DAY, null));
        assertThrows(IllegalArgumentException.class, () -> new Sm2State(Double.NaN, 0, 0, DAY, null));
        assertThrows(IllegalArgumentException.class, () -> new Sm2State(2.5, -1, 0, DAY, null));
        assertThrows(IllegalArgumentException.class, () -> new Sm2State(2.5, 0, -1, DAY, null));
        assertThrows(NullPointerException.class, () -> new Sm2State(2.5, 0, 0, null, null));
        assertDoesNotThrow(() -> new Sm2State(1.3, 0, 0, DAY, null));
    }

    @Test
    @DisplayName("isDue: przed terminem false, w dniu terminu i po nim true")
    void isDue()
    {
        Sm2State s = new Sm2State(2.5, 1, 1, DAY, DAY.minusDays(1));
        assertFalse(s.isDue(DAY.minusDays(1)));
        assertTrue(s.isDue(DAY));
        assertTrue(s.isDue(DAY.plusDays(3)));
    }

    @Test
    @DisplayName("dueToday przesuwa przyszły termin na dziś i zachowuje resztę stanu")
    void dueTodayMovesFutureDate()
    {
        Sm2State s = new Sm2State(2.2, 3, 15, DAY.plusDays(10), DAY.minusDays(5));
        Sm2State moved = Sm2Scheduler.dueToday(s, DAY);
        assertEquals(DAY, moved.dueDate());
        assertEquals(s.easiness(), moved.easiness(), EPS);
        assertEquals(s.repetitions(), moved.repetitions());
        assertEquals(s.intervalDays(), moved.intervalDays());
        assertEquals(s.lastReviewDate(), moved.lastReviewDate());
    }

    @Test
    @DisplayName("dueToday nie przesuwa terminu, który już minął")
    void dueTodayKeepsOverdueDate()
    {
        Sm2State s = new Sm2State(2.5, 1, 1, DAY.minusDays(3), DAY.minusDays(4));
        assertSame(s, Sm2Scheduler.dueToday(s, DAY));
    }

    @ParameterizedTest(name = "q={0} → powtórz w sesji: {1}")
    @CsvSource({"0, true", "1, true", "2, true", "3, true", "4, false", "5, false"})
    @DisplayName("W tej samej sesji wracają karty z oceną poniżej 4")
    void repeatInSession(int quality, boolean expected)
    {
        assertEquals(expected, Sm2Scheduler.repeatInSession(quality));
    }

    @ParameterizedTest(name = "{0} → q={1}")
    @CsvSource({"DONT_KNOW, 1", "HARD, 3", "KNOW, 5"})
    @DisplayName("Przyciski mapują się na jakość 1, 3 i 5")
    void gradeMapping(FlashcardGrade grade, int quality)
    {
        assertEquals(quality, grade.quality());
    }

    @Test
    @DisplayName("Trzy przyciski zmieniają EF w obie strony")
    void gradesAdaptEasiness()
    {
        Sm2State s = new Sm2State(2.5, 2, 6, DAY, DAY);
        assertEquals(2.5, Sm2Scheduler.review(s, FlashcardGrade.DONT_KNOW, DAY).easiness(), EPS);
        assertEquals(2.36, Sm2Scheduler.review(s, FlashcardGrade.HARD, DAY).easiness(), EPS);
        assertEquals(2.6, Sm2Scheduler.review(s, FlashcardGrade.KNOW, DAY).easiness(), EPS);
        assertEquals(0, Sm2Scheduler.review(s, FlashcardGrade.DONT_KNOW, DAY).repetitions());
    }

    @Test
    @DisplayName("Karta oceniana „z trudem” wraca szybciej niż karta oceniana „wiem”")
    void hardCardComesBackSooner()
    {
        Sm2State hard = Sm2State.newCard(DAY), easy = Sm2State.newCard(DAY);
        for (int i = 0; i < 5; i++) {
            hard = Sm2Scheduler.review(hard, FlashcardGrade.HARD, DAY);
            easy = Sm2Scheduler.review(easy, FlashcardGrade.KNOW, DAY);
        }
        assertTrue(hard.intervalDays() < easy.intervalDays(), hard + " vs " + easy);
    }
}
