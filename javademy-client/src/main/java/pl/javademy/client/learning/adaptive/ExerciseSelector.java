package pl.javademy.client.learning.adaptive;

import pl.javademy.client.model.Exercise;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Dobiera kolejne zadanie w trybie „Practice”.
 * <p>
 * Kandydatami są nierozwiązane zadania z ukończonych lekcji. Wybierane jest to, dla którego
 * przewidywane prawdopodobieństwo sukcesu jest najbliższe {@value #TARGET_PROBABILITY},
 * czyli zadanie wymagające, ale w zasięgu ucznia. Przy remisie wygrywa niższy poziom
 * trudności, a potem mniejszy identyfikator, więc wynik jest deterministyczny.
 * Ostatnio pokazane zadanie jest pomijane, jeśli jest inny kandydat.
 */
public final class ExerciseSelector
{
    /** Docelowe prawdopodobieństwo sukcesu. */
    public static final double TARGET_PROBABILITY = 0.7;

    private ExerciseSelector() {}

    /**
     * Wylicza przewidywane prawdopodobieństwo poprawnego rozwiązania zadania.
     *
     * @param exercise zadanie
     * @param ratings  umiejętności ucznia
     * @return prawdopodobieństwo z przedziału [0, 1]
     */
    public static double probability(Exercise exercise, SkillRatings ratings)
    {
        Objects.requireNonNull(exercise, "exercise");
        Objects.requireNonNull(ratings, "ratings");
        return EloRating.successProbability(ratings.rating(exercise.getTopicId()), EloRating.difficulty(exercise.getDifficulty()));
    }

    /**
     * Wybiera kolejne zadanie do ćwiczenia.
     *
     * @param exercises          wszystkie zadania
     * @param completedLessonIds identyfikatory ukończonych lekcji
     * @param solvedExerciseIds  identyfikatory zadań już rozwiązanych poprawnie
     * @param ratings            umiejętności ucznia
     * @param previousExerciseId identyfikator ostatnio pokazanego zadania albo {@code null}
     * @return wybrane zadanie albo pusty wynik, gdy nie ma kandydatów
     */
    public static Optional<Exercise> next(Collection<? extends Exercise> exercises, Set<String> completedLessonIds,
                                          Set<String> solvedExerciseIds, SkillRatings ratings, String previousExerciseId)
    {
        Objects.requireNonNull(exercises, "exercises");
        Objects.requireNonNull(completedLessonIds, "completedLessonIds");
        Objects.requireNonNull(solvedExerciseIds, "solvedExerciseIds");
        Objects.requireNonNull(ratings, "ratings");

        List<Exercise> candidates = exercises.stream()
                .filter(e -> completedLessonIds.contains(e.getLessonId()))
                .filter(e -> !solvedExerciseIds.contains(e.getId()))
                .map(Exercise.class::cast)
                .toList();
        if (candidates.size() > 1 && previousExerciseId != null)
            candidates = candidates.stream().filter(e -> !e.getId().equals(previousExerciseId)).toList();

        Comparator<Exercise> order = Comparator
                .comparingDouble((Exercise e) -> Math.abs(probability(e, ratings) - TARGET_PROBABILITY))
                .thenComparingInt(Exercise::getDifficulty)
                .thenComparing(Exercise::getId);
        return candidates.stream().min(order);
    }
}
