package pl.javademy.client.learning.adaptive;

/**
 * Model Elo do szacowania umiejętności ucznia (R. Pelánek, 2016).
 * <p>
 * Umiejętność ucznia θ i trudność zadania d leżą na tej samej skali.
 * Prawdopodobieństwo poprawnej odpowiedzi to {@code P = 1 / (1 + e^{-(θ − d)})},
 * a po odpowiedzi umiejętność zmienia się o {@code K · (wynik − P)}, gdzie wynik to 1 albo 0.
 * Trudność zadania wynika z jego poziomu w treściach: 1 → −1, 2 → 0, 3 → +1.
 */
public final class EloRating
{
    /** Stała uczenia K. */
    public static final double K = 0.4;

    /** Początkowa umiejętność ucznia w każdym temacie. */
    public static final double INITIAL_RATING = 0.0;

    private EloRating() {}

    /**
     * Zamienia poziom trudności zadania na trudność d w modelu Elo.
     *
     * @param level poziom trudności zadania 1–3
     * @return −1, 0 albo +1
     * @throws IllegalArgumentException gdy poziom jest spoza 1–3
     */
    public static double difficulty(int level)
    {
        return switch (level) {
            case 1 -> -1.0;
            case 2 -> 0.0;
            case 3 -> 1.0;
            default -> throw new IllegalArgumentException("Poziom trudności poza zakresem 1–3: " + level);
        };
    }

    /**
     * Wylicza prawdopodobieństwo poprawnej odpowiedzi.
     *
     * @param rating     umiejętność ucznia θ
     * @param difficulty trudność zadania d
     * @return prawdopodobieństwo z przedziału [0, 1]
     */
    public static double successProbability(double rating, double difficulty)
    {
        return 1.0 / (1.0 + Math.exp(-(rating - difficulty)));
    }

    /**
     * Wylicza umiejętność ucznia po odpowiedzi.
     *
     * @param rating     umiejętność przed odpowiedzią
     * @param difficulty trudność zadania
     * @param correct    czy odpowiedź była poprawna
     * @return nowa umiejętność
     */
    public static double updatedRating(double rating, double difficulty, boolean correct)
    {
        double outcome = correct ? 1.0 : 0.0;
        return rating + K * (outcome - successProbability(rating, difficulty));
    }
}
