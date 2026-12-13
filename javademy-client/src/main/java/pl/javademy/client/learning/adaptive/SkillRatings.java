package pl.javademy.client.learning.adaptive;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Umiejętności ucznia w modelu Elo, liczone osobno dla każdego tematu.
 * <p>
 * Oceny nie są przechowywane ani synchronizowane: zawsze można je odtworzyć z historii prób
 * metodą {@link #replay(Iterable)}, bo dla tej samej kolejności prób wynik jest identyczny.
 */
public final class SkillRatings
{
    /**
     * Wynik jednej próby potrzebny do aktualizacji oceny.
     *
     * @param topicId identyfikator tematu
     * @param level   poziom trudności zadania 1–3
     * @param correct czy odpowiedź była poprawna
     */
    public record Outcome(String topicId, int level, boolean correct) {}

    private final Map<String, Double> ratings = new HashMap<>();

    /** Tworzy zbiór ocen, w którym każdy temat ma ocenę początkową. */
    public SkillRatings() {}

    /**
     * Odtwarza oceny z historii prób, w podanej kolejności.
     *
     * @param history próby od najstarszej do najnowszej
     * @return oceny po uwzględnieniu wszystkich prób
     */
    public static SkillRatings replay(Iterable<Outcome> history)
    {
        Objects.requireNonNull(history, "history");
        SkillRatings result = new SkillRatings();
        for (Outcome o : history) result.record(o.topicId(), o.level(), o.correct());
        return result;
    }

    /**
     * Zwraca umiejętność ucznia w temacie.
     *
     * @param topicId identyfikator tematu
     * @return ocena θ; {@value EloRating#INITIAL_RATING} dla tematu bez prób
     */
    public double rating(String topicId)
    {
        return ratings.getOrDefault(requireTopic(topicId), EloRating.INITIAL_RATING);
    }

    /**
     * Uwzględnia wynik próby w ocenie tematu.
     *
     * @param topicId identyfikator tematu
     * @param level   poziom trudności zadania 1–3
     * @param correct czy odpowiedź była poprawna
     * @return nowa ocena tematu
     * @throws IllegalArgumentException gdy temat jest pusty albo poziom jest spoza 1–3
     */
    public double record(String topicId, int level, boolean correct)
    {
        double difficulty = EloRating.difficulty(level);
        double updated = EloRating.updatedRating(rating(topicId), difficulty, correct);
        ratings.put(topicId, updated);
        return updated;
    }

    /**
     * Zwraca niemodyfikowalną kopię ocen tematów, które miały co najmniej jedną próbę.
     *
     * @return mapa temat → ocena
     */
    public Map<String, Double> snapshot()
    {
        return Map.copyOf(ratings);
    }

    private static String requireTopic(String topicId)
    {
        if (topicId == null || topicId.isBlank()) throw new IllegalArgumentException("Pusty identyfikator tematu");
        return topicId;
    }
}
