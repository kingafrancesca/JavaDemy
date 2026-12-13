package pl.javademy.client.learning.adaptive;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.TempAppHome;
import pl.javademy.client.model.CodeExercise;
import pl.javademy.client.model.Exercise;
import pl.javademy.client.model.QuizExercise;
import pl.javademy.client.storage.DataStorage;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Testy doboru zadań w trybie „Practice”: {@link ExerciseSelector}. */
class ExerciseSelectorTest
{
    private static final double EPS = 1e-9;

    private static Exercise quiz(String id, String lesson, String topic, int level)
    {
        return new QuizExercise(id, "?", topic, lesson, level, new String[0], List.of("a", "b"), "a");
    }

    private static Exercise code(String id, String lesson, String topic, int level)
    {
        return new CodeExercise(id, "?", topic, lesson, level, new String[0], "", "", null, "");
    }

    private static final List<Exercise> LOOPS = List.of(
            quiz("q1", "L-loops", "loops", 1),
            quiz("q2", "L-loops", "loops", 2),
            quiz("q3", "L-loops", "loops", 3));

    private static SkillRatings ratingFor(String topic, double target)
    {
        SkillRatings r = new SkillRatings();
        while (r.rating(topic) < target - 1e-3) r.record(topic, 3, true);
        return r;
    }

    private static Optional<Exercise> pick(Collection<Exercise> all, Set<String> completed, Set<String> solved, SkillRatings r)
    {
        return ExerciseSelector.next(all, completed, solved, r, null);
    }

    @Test
    @DisplayName("Bez ukończonych lekcji nie ma kandydatów")
    void noCompletedLessons()
    {
        assertTrue(pick(LOOPS, Set.of(), Set.of(), new SkillRatings()).isEmpty());
    }

    @Test
    @DisplayName("Pusta lista zadań daje pusty wynik")
    void noExercises()
    {
        assertTrue(pick(List.of(), Set.of("L-loops"), Set.of(), new SkillRatings()).isEmpty());
    }

    @Test
    @DisplayName("Zadania z nieukończonych lekcji są pomijane")
    void onlyCompletedLessons()
    {
        List<Exercise> all = new ArrayList<>(LOOPS);
        all.add(quiz("a1", "L-arrays", "arrays", 1));
        for (int i = 0; i < 10; i++) {
            Optional<Exercise> e = pick(all, Set.of("L-arrays"), Set.of(), new SkillRatings());
            assertEquals("a1", e.orElseThrow().getId());
        }
    }

    @Test
    @DisplayName("Rozwiązane zadania są pomijane, a gdy wszystkie są rozwiązane, wynik jest pusty")
    void solvedAreSkipped()
    {
        assertEquals("q2", pick(LOOPS, Set.of("L-loops"), Set.of("q1"), new SkillRatings()).orElseThrow().getId());
        assertTrue(pick(LOOPS, Set.of("L-loops"), Set.of("q1", "q2", "q3"), new SkillRatings()).isEmpty());
    }

    @Test
    @DisplayName("θ = 0: wybiera poziom 1 (P ≈ 0,73 jest najbliżej 0,7)")
    void beginnerGetsEasy()
    {
        assertEquals("q1", pick(LOOPS, Set.of("L-loops"), Set.of(), new SkillRatings()).orElseThrow().getId());
    }

    @Test
    @DisplayName("θ ≈ 1: wybiera poziom 2")
    void intermediateGetsMedium()
    {
        assertEquals("q2", pick(LOOPS, Set.of("L-loops"), Set.of(), ratingFor("loops", 1.0)).orElseThrow().getId());
    }

    @Test
    @DisplayName("θ ≈ 2: wybiera poziom 3")
    void advancedGetsHard()
    {
        assertEquals("q3", pick(LOOPS, Set.of("L-loops"), Set.of(), ratingFor("loops", 2.0)).orElseThrow().getId());
    }

    @Test
    @DisplayName("Słaby uczeń (θ < 0) dostaje najłatwiejsze dostępne zadanie")
    void strugglingStudentGetsEasiest()
    {
        SkillRatings r = new SkillRatings();
        for (int i = 0; i < 10; i++) r.record("loops", 1, false);
        assertTrue(r.rating("loops") < 0);
        assertEquals("q1", pick(LOOPS, Set.of("L-loops"), Set.of(), r).orElseThrow().getId());
    }

    @Test
    @DisplayName("Ocena liczy się osobno dla tematu każdego zadania")
    void usesTopicOfEachExercise()
    {
        List<Exercise> all = List.of(quiz("loops-3", "L-loops", "loops", 3), quiz("arrays-1", "L-arrays", "arrays", 1));
        Set<String> both = Set.of("L-loops", "L-arrays");
        assertEquals("arrays-1", pick(all, both, Set.of(), new SkillRatings()).orElseThrow().getId());

        SkillRatings r = ratingFor("loops", 2.0);
        for (int i = 0; i < 10; i++) r.record("arrays", 1, false);
        assertTrue(r.rating("arrays") < -1.0);
        assertEquals("loops-3", pick(all, both, Set.of(), r).orElseThrow().getId());
    }

    @Test
    @DisplayName("Remis: niższy poziom, potem mniejszy identyfikator")
    void tieBreak()
    {
        List<Exercise> all = List.of(quiz("q-b", "L", "t", 1), quiz("q-a", "L", "t", 1), quiz("q-c", "L", "t", 1));
        assertEquals("q-a", pick(all, Set.of("L"), Set.of(), new SkillRatings()).orElseThrow().getId());
    }

    @Test
    @DisplayName("Wynik nie zależy od kolejności zadań na liście")
    void orderIndependent()
    {
        List<Exercise> shuffled = new ArrayList<>(LOOPS);
        for (long seed = 0; seed < 20; seed++) {
            Collections.shuffle(shuffled, new Random(seed));
            assertEquals("q1", pick(shuffled, Set.of("L-loops"), Set.of(), new SkillRatings()).orElseThrow().getId());
        }
    }

    @Test
    @DisplayName("Ostatnio pokazane zadanie jest pomijane, jeśli jest inny kandydat")
    void previousIsSkipped()
    {
        Optional<Exercise> e = ExerciseSelector.next(LOOPS, Set.of("L-loops"), Set.of(), new SkillRatings(), "q1");
        assertEquals("q2", e.orElseThrow().getId());
    }

    @Test
    @DisplayName("Ostatnio pokazane zadanie wraca, gdy jest jedynym kandydatem")
    void previousReturnedWhenOnlyCandidate()
    {
        Optional<Exercise> e = ExerciseSelector.next(LOOPS, Set.of("L-loops"), Set.of("q2", "q3"), new SkillRatings(), "q1");
        assertEquals("q1", e.orElseThrow().getId());
    }

    @Test
    @DisplayName("Nieznany identyfikator ostatniego zadania niczego nie zmienia")
    void unknownPreviousIgnored()
    {
        Optional<Exercise> e = ExerciseSelector.next(LOOPS, Set.of("L-loops"), Set.of(), new SkillRatings(), "x");
        assertEquals("q1", e.orElseThrow().getId());
    }

    @Test
    @DisplayName("Quizy i zadania z kodem są równorzędnymi kandydatami")
    void quizAndCodeAreBothCandidates()
    {
        List<Exercise> all = List.of(quiz("q", "L", "t", 3), code("c", "L", "t", 1));
        assertEquals("c", pick(all, Set.of("L"), Set.of(), new SkillRatings()).orElseThrow().getId());
    }

    @Test
    @DisplayName("probability zgadza się z EloRating")
    void probabilityMatchesElo()
    {
        SkillRatings r = ratingFor("loops", 1.0);
        Exercise e = LOOPS.get(2);
        assertEquals(EloRating.successProbability(r.rating("loops"), 1.0), ExerciseSelector.probability(e, r), EPS);
    }

    @Test
    @DisplayName("null w argumentach jest odrzucany")
    void nullsAreRejected()
    {
        SkillRatings r = new SkillRatings();
        assertThrows(NullPointerException.class, () -> ExerciseSelector.next(null, Set.of(), Set.of(), r, null));
        assertThrows(NullPointerException.class, () -> ExerciseSelector.next(LOOPS, null, Set.of(), r, null));
        assertThrows(NullPointerException.class, () -> ExerciseSelector.next(LOOPS, Set.of(), null, r, null));
        assertThrows(NullPointerException.class, () -> ExerciseSelector.next(LOOPS, Set.of(), Set.of(), null, null));
        assertThrows(NullPointerException.class, () -> ExerciseSelector.probability(null, r));
    }

    @Test
    @DisplayName("Symulacja: uczeń, który zawsze odpowiada poprawnie, dostaje coraz trudniejsze zadania")
    void adaptsUpForStrongStudent()
    {
        List<Exercise> pool = new ArrayList<>();
        for (int level = 1; level <= 3; level++)
            for (int i = 0; i < 10; i++) pool.add(quiz("q" + level + "-" + i, "L", "t", level));
        SkillRatings r = new SkillRatings();
        Set<String> solved = new HashSet<>();
        List<Integer> levels = new ArrayList<>();
        String previous = null;
        for (int step = 0; step < 15; step++) {
            Exercise e = ExerciseSelector.next(pool, Set.of("L"), solved, r, previous).orElseThrow();
            levels.add(e.getDifficulty());
            r.record(e.getTopicId(), e.getDifficulty(), true);
            solved.add(e.getId());
            previous = e.getId();
        }
        assertEquals(1, levels.getFirst());
        assertEquals(3, levels.getLast());
        for (int i = 1; i < levels.size(); i++) assertTrue(levels.get(i) >= levels.get(i - 1), levels.toString());
    }

    @Test
    @DisplayName("Symulacja: po serii porażek selektor wraca do łatwiejszych zadań")
    void adaptsDownAfterFailures()
    {
        List<Exercise> pool = new ArrayList<>();
        for (int level = 1; level <= 3; level++)
            for (int i = 0; i < 10; i++) pool.add(quiz("q" + level + "-" + i, "L", "t", level));
        SkillRatings r = ratingFor("t", 2.0);
        assertEquals(3, ExerciseSelector.next(pool, Set.of("L"), Set.of(), r, null).orElseThrow().getDifficulty());
        for (int i = 0; i < 8; i++) r.record("t", 3, false);
        assertEquals(1, ExerciseSelector.next(pool, Set.of("L"), Set.of(), r, null).orElseThrow().getDifficulty());
    }

    @Test
    @ExtendWith(TempAppHome.class)
    @DisplayName("Na prawdziwych treściach: po ukończeniu lekcji 1 wybiera zadanie z tej lekcji, a po rozwiązaniu wszystkich zwraca pusty wynik")
    void worksOnRealContent()
    {
        List<Exercise> all = new DataStorage().loadExercises();
        Set<String> completed = Set.of("lesson-intro-1");
        Set<String> solved = new HashSet<>();
        SkillRatings r = new SkillRatings();
        long inLesson = all.stream().filter(e -> e.getLessonId().equals("lesson-intro-1")).count();
        for (int i = 0; i < inLesson; i++) {
            Exercise e = ExerciseSelector.next(all, completed, solved, r, null).orElseThrow();
            assertEquals("lesson-intro-1", e.getLessonId());
            assertTrue(solved.add(e.getId()), "powtórzone zadanie " + e.getId());
            r.record(e.getTopicId(), e.getDifficulty(), true);
        }
        assertTrue(ExerciseSelector.next(all, completed, solved, r, null).isEmpty());
    }
}
