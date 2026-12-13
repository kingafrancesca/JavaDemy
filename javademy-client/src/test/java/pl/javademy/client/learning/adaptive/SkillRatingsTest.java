package pl.javademy.client.learning.adaptive;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Testy ocen umiejętności w tematach: {@link SkillRatings}. */
class SkillRatingsTest
{
    private static final double EPS = 1e-9;

    @Test
    @DisplayName("Temat bez prób ma ocenę początkową 0")
    void defaultRating()
    {
        assertEquals(0.0, new SkillRatings().rating("loops"), EPS);
    }

    @Test
    @DisplayName("record zwraca nową ocenę i zapisuje ją dla tematu")
    void recordUpdatesTopic()
    {
        SkillRatings r = new SkillRatings();
        double value = r.record("loops", 2, true);
        assertEquals(0.2, value, EPS);
        assertEquals(0.2, r.rating("loops"), EPS);
    }

    @Test
    @DisplayName("Próba w jednym temacie nie zmienia innych tematów")
    void topicsAreIndependent()
    {
        SkillRatings r = new SkillRatings();
        r.record("loops", 2, true);
        r.record("arrays", 2, false);
        assertEquals(0.2, r.rating("loops"), EPS);
        assertEquals(-0.2, r.rating("arrays"), EPS);
        assertEquals(0.0, r.rating("strings"), EPS);
    }

    @Test
    @DisplayName("replay daje to samo co kolejne wywołania record")
    void replayEqualsSequentialRecord()
    {
        List<SkillRatings.Outcome> history = List.of(
                new SkillRatings.Outcome("loops", 1, true),
                new SkillRatings.Outcome("loops", 3, false),
                new SkillRatings.Outcome("arrays", 2, true),
                new SkillRatings.Outcome("loops", 2, true));
        SkillRatings manual = new SkillRatings();
        for (SkillRatings.Outcome o : history) manual.record(o.topicId(), o.level(), o.correct());
        assertEquals(manual.snapshot(), SkillRatings.replay(history).snapshot());
    }

    @Test
    @DisplayName("replay jest deterministyczny")
    void replayIsDeterministic()
    {
        List<SkillRatings.Outcome> history = List.of(
                new SkillRatings.Outcome("loops", 2, true),
                new SkillRatings.Outcome("loops", 2, false),
                new SkillRatings.Outcome("loops", 3, true));
        assertEquals(SkillRatings.replay(history).snapshot(), SkillRatings.replay(history).snapshot());
    }

    @Test
    @DisplayName("replay pustej historii daje oceny początkowe")
    void replayEmpty()
    {
        SkillRatings r = SkillRatings.replay(List.of());
        assertTrue(r.snapshot().isEmpty());
        assertEquals(0.0, r.rating("loops"), EPS);
    }

    @Test
    @DisplayName("snapshot jest kopią tylko do odczytu")
    void snapshotIsReadOnlyCopy()
    {
        SkillRatings r = new SkillRatings();
        r.record("loops", 2, true);
        Map<String, Double> snapshot = r.snapshot();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put("x", 1.0));
        r.record("loops", 2, true);
        assertEquals(0.2, snapshot.get("loops"), EPS);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("Pusty identyfikator tematu jest odrzucany")
    void blankTopicIsRejected(String topic)
    {
        SkillRatings r = new SkillRatings();
        assertThrows(IllegalArgumentException.class, () -> r.rating(topic));
        assertThrows(IllegalArgumentException.class, () -> r.record(topic, 2, true));
    }

    @Test
    @DisplayName("Poziom spoza 1–3 jest odrzucany i nie zmienia oceny")
    void invalidLevelIsRejected()
    {
        SkillRatings r = new SkillRatings();
        assertThrows(IllegalArgumentException.class, () -> r.record("loops", 4, true));
        assertTrue(r.snapshot().isEmpty());
    }

    @Test
    @DisplayName("replay odrzuca null")
    void replayRejectsNull()
    {
        assertThrows(NullPointerException.class, () -> SkillRatings.replay(null));
    }
}
