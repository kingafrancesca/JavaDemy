package pl.javademy.client.learning.adaptive;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** Testy modelu Elo: {@link EloRating}. */
class EloRatingTest
{
    private static final double EPS = 1e-9;

    @ParameterizedTest(name = "poziom {0} → d = {1}")
    @CsvSource({"1, -1.0", "2, 0.0", "3, 1.0"})
    @DisplayName("Poziom trudności 1–3 mapuje się na −1, 0, +1")
    void difficultyMapping(int level, double expected)
    {
        assertEquals(expected, EloRating.difficulty(level), EPS);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4, -1, 99})
    @DisplayName("Poziom spoza 1–3 jest odrzucany")
    void invalidLevelIsRejected(int level)
    {
        assertThrows(IllegalArgumentException.class, () -> EloRating.difficulty(level));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-2.0, -1.0, 0.0, 0.5, 3.0})
    @DisplayName("Gdy θ = d, prawdopodobieństwo sukcesu wynosi 0,5")
    void equalRatingGivesHalf(double value)
    {
        assertEquals(0.5, EloRating.successProbability(value, value), EPS);
    }

    @Test
    @DisplayName("Znana wartość: P(θ = 1, d = 0) = 1 / (1 + e⁻¹)")
    void knownValue()
    {
        assertEquals(0.7310585786300049, EloRating.successProbability(1, 0), EPS);
        assertEquals(0.2689414213699951, EloRating.successProbability(0, 1), EPS);
    }

    @Test
    @DisplayName("P(θ, d) + P(d, θ) = 1")
    void symmetry()
    {
        for (double a = -3; a <= 3; a += 0.5)
            for (double b = -3; b <= 3; b += 0.5)
                assertEquals(1.0, EloRating.successProbability(a, b) + EloRating.successProbability(b, a), EPS);
    }

    @Test
    @DisplayName("Prawdopodobieństwo rośnie z umiejętnością i maleje z trudnością")
    void monotonic()
    {
        double previous = 0;
        for (double theta = -5; theta <= 5; theta += 0.25) {
            double p = EloRating.successProbability(theta, 0);
            assertTrue(p > previous);
            previous = p;
        }
        assertTrue(EloRating.successProbability(0, -1) > EloRating.successProbability(0, 0));
        assertTrue(EloRating.successProbability(0, 0) > EloRating.successProbability(0, 1));
    }

    @Test
    @DisplayName("Skrajne wartości dają wynik z [0, 1], bez NaN")
    void extremeValues()
    {
        assertEquals(1.0, EloRating.successProbability(1000, 0), EPS);
        assertEquals(0.0, EloRating.successProbability(-1000, 0), EPS);
        assertFalse(Double.isNaN(EloRating.successProbability(Double.MAX_VALUE, -Double.MAX_VALUE)));
    }

    @Test
    @DisplayName("Od θ = 0 przy d = 0: sukces daje +0,2, porażka −0,2 (K = 0,4)")
    void updateMagnitude()
    {
        assertEquals(0.2, EloRating.updatedRating(0, 0, true), EPS);
        assertEquals(-0.2, EloRating.updatedRating(0, 0, false), EPS);
    }

    @Test
    @DisplayName("Sukces zawsze podnosi ocenę, porażka zawsze ją obniża, a zmiana nie przekracza K")
    void updateDirectionAndBound()
    {
        for (double theta = -3; theta <= 3; theta += 0.5)
            for (int level = 1; level <= 3; level++) {
                double d = EloRating.difficulty(level);
                double up = EloRating.updatedRating(theta, d, true);
                double down = EloRating.updatedRating(theta, d, false);
                assertTrue(up > theta);
                assertTrue(down < theta);
                assertTrue(up - theta <= EloRating.K);
                assertTrue(theta - down <= EloRating.K);
            }
    }

    @Test
    @DisplayName("Trudne zadanie rozwiązane poprawnie podnosi ocenę bardziej niż łatwe")
    void harderSuccessCountsMore()
    {
        double easy = EloRating.updatedRating(0, EloRating.difficulty(1), true);
        double hard = EloRating.updatedRating(0, EloRating.difficulty(3), true);
        assertTrue(hard > easy);
    }

    @Test
    @DisplayName("Porażka na łatwym zadaniu obniża ocenę bardziej niż na trudnym")
    void easyFailureCostsMore()
    {
        double easy = EloRating.updatedRating(0, EloRating.difficulty(1), false);
        double hard = EloRating.updatedRating(0, EloRating.difficulty(3), false);
        assertTrue(easy < hard);
    }

    @Test
    @DisplayName("Seria sukcesów na poziomie 2 rośnie monotonicznie, ale coraz wolniej")
    void successSeriesConverges()
    {
        double theta = 0, previousGain = Double.MAX_VALUE;
        for (int i = 0; i < 20; i++) {
            double next = EloRating.updatedRating(theta, 0, true);
            double gain = next - theta;
            assertTrue(gain > 0);
            assertTrue(gain < previousGain);
            previousGain = gain;
            theta = next;
        }
    }
}
