package pl.javademy.client.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Testy jednostkowe sprawdzania odpowiedzi w {@link QuizExercise}. */
class QuizExerciseTest
{
    private static QuizExercise quiz(String correct, String... options)
    {
        return new QuizExercise("q", "Pytanie?", "t", "l", 1, new String[0], List.of(options), correct);
    }

    @Test
    @DisplayName("Dokładnie ta sama odpowiedź jest poprawna")
    void exactAnswerIsCorrect()
    {
        assertTrue(quiz("int liczba = 5;", "int liczba = 5;", "int Liczba = 5;").checkAnswer("int liczba = 5;"));
    }

    @ParameterizedTest
    @ValueSource(strings = {" wiekUcznia", "wiekUcznia ", "\twiekUcznia\n", "  wiekUcznia  "})
    @DisplayName("Białe znaki na początku i końcu są ignorowane")
    void surroundingWhitespaceIsIgnored(String answer)
    {
        assertTrue(quiz("wiekUcznia", "wiekUcznia", "WiekUcznia").checkAnswer(answer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"WiekUcznia", "WIEKUCZNIA", "wiekucznia", "wiek_ucznia"})
    @DisplayName("Wielkość liter ma znaczenie")
    void caseMatters(String answer)
    {
        assertFalse(quiz("wiekUcznia", "wiekUcznia", "WiekUcznia").checkAnswer(answer));
    }

    @Test
    @DisplayName("Spacje w środku odpowiedzi mają znaczenie")
    void innerWhitespaceMatters()
    {
        assertFalse(quiz("int x = 5;", "int x = 5;").checkAnswer("int x  = 5;"));
    }

    @Test
    @DisplayName("null i pusty tekst są błędne")
    void nullAndEmptyAreWrong()
    {
        QuizExercise q = quiz("a", "a", "b");
        assertFalse(q.checkAnswer(null));
        assertFalse(q.checkAnswer(""));
        assertFalse(q.checkAnswer("   "));
    }

    @Test
    @DisplayName("Gettery zwracają dane z konstruktora")
    void gettersReturnConstructorData()
    {
        QuizExercise q = new QuizExercise("q-1", "Treść", "loops", "lesson-loops-1", 3, new String[]{"tag"}, List.of("a", "b"), "b");
        assertEquals("q-1", q.getId());
        assertEquals("Treść", q.getContent());
        assertEquals("loops", q.getTopicId());
        assertEquals("lesson-loops-1", q.getLessonId());
        assertEquals(3, q.getDifficulty());
        assertArrayEquals(new String[]{"tag"}, q.getErrorTags());
        assertEquals(List.of("a", "b"), q.getOptions());
        assertEquals("b", q.getCorrectAnswer());
    }
}
