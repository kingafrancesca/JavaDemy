package pl.javademy.client.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import pl.javademy.client.app.TempAppHome;
import pl.javademy.client.engine.WorkspaceFiles;
import pl.javademy.client.model.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testy spójności treści kursu z {@code /content/*.json}: liczności, identyfikatory,
 * powiązania między tematami, lekcjami i zadaniami, poprawność quizów i zadań z kodem
 * oraz zgodność odwołań do plików wejściowych z zasobami.
 */
@ExtendWith(TempAppHome.class)
class ContentIntegrityTest
{
    private static final int TOPIC_COUNT = 14;
    private static final int LESSON_COUNT = 14;
    private static final int EXERCISE_COUNT = 459;
    private static final int QUIZ_COUNT = 390;
    private static final int CODE_COUNT = 69;

    private DataStorage storage;
    private List<Topic> topics;
    private List<Lesson> lessons;
    private List<Exercise> exercises;
    private Map<String, Lesson> lessonsById;

    @BeforeEach
    void load()
    {
        storage = new DataStorage();
        topics = storage.loadTopics();
        lessons = storage.loadLessons();
        exercises = storage.loadExercises();
        lessonsById = lessons.stream().collect(Collectors.toMap(Lesson::getId, Function.identity()));
    }

    private static JsonArray raw(String file)
    {
        String resource = "/content/" + file;
        try (InputStream in = DataStorage.class.getResourceAsStream(resource)) {
            assertNotNull(in, "Brak zasobu " + resource);
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonArray();
            }
        }
        catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static Set<String> keys(JsonElement el)
    {
        return el.getAsJsonObject().keySet();
    }

    private static <T> void assertUnique(List<T> values, String what)
    {
        Set<T> seen = new HashSet<>();
        List<T> duplicates = values.stream().filter(v -> !seen.add(v)).toList();
        assertTrue(duplicates.isEmpty(), what + " - duplikaty: " + duplicates);
    }

    private List<QuizExercise> quizzes()
    {
        return exercises.stream().filter(QuizExercise.class::isInstance).map(QuizExercise.class::cast).toList();
    }

    private List<CodeExercise> codeExercises()
    {
        return exercises.stream().filter(CodeExercise.class::isInstance).map(CodeExercise.class::cast).toList();
    }

    @Test
    @DisplayName("Wszystkie pliki treści są w zasobach i dają się wczytać")
    void allContentResourcesLoad()
    {
        assertEquals(TOPIC_COUNT, topics.size());
        assertEquals(LESSON_COUNT, lessons.size());
        assertEquals(EXERCISE_COUNT, exercises.size());
    }

    @Test
    @DisplayName("Kolejne wczytania zwracają te same treści")
    void loadingIsRepeatable()
    {
        DataStorage other = new DataStorage();
        assertEquals(topics.stream().map(Topic::getId).toList(), other.loadTopics().stream().map(Topic::getId).toList());
        assertEquals(lessons.stream().map(Lesson::getId).toList(), other.loadLessons().stream().map(Lesson::getId).toList());
        assertEquals(exercises.stream().map(Exercise::getId).toList(), other.loadExercises().stream().map(Exercise::getId).toList());
    }

    @Test
    @DisplayName("Tematy: unikalne id, niepuste nazwy i opisy, kolejność 1..14")
    void topicsAreWellFormed()
    {
        assertUnique(topics.stream().map(Topic::getId).toList(), "id tematów");
        for (Topic t : topics) {
            assertFalse(t.getId().isBlank());
            assertFalse(t.getName() == null || t.getName().isBlank(), t.getId());
        }
        JsonArray raw = raw("topics.json");
        List<Integer> orders = new ArrayList<>();
        for (JsonElement el : raw) {
            JsonObject o = el.getAsJsonObject();
            assertFalse(o.get("description").getAsString().isBlank(), o.get("id").getAsString());
            orders.add(o.get("order").getAsInt());
        }
        Collections.sort(orders);
        assertEquals(IntStream.rangeClosed(1, TOPIC_COUNT).boxed().toList(), orders);
    }

    @Test
    @DisplayName("Tematy: lessonIds wskazują istniejące lekcje tego samego tematu")
    void topicLessonIdsAreConsistent()
    {
        for (JsonElement el : raw("topics.json")) {
            JsonObject o = el.getAsJsonObject();
            String topicId = o.get("id").getAsString();
            for (JsonElement lessonId : o.getAsJsonArray("lessonIds")) {
                Lesson lesson = lessonsById.get(lessonId.getAsString());
                assertNotNull(lesson, topicId + " -> " + lessonId);
                assertEquals(topicId, lesson.getTopicId());
            }
        }
    }

    @Test
    @DisplayName("Lekcje: unikalne id, istniejący temat, każdy temat ma lekcję")
    void lessonsReferenceTopics()
    {
        assertUnique(lessons.stream().map(Lesson::getId).toList(), "id lekcji");
        Set<String> topicIds = topics.stream().map(Topic::getId).collect(Collectors.toSet());
        for (Lesson l : lessons) {
            assertFalse(l.getTitle().isBlank(), l.getId());
            assertTrue(topicIds.contains(l.getTopicId()), l.getId() + " -> " + l.getTopicId());
        }
        Set<String> withLesson = lessons.stream().map(Lesson::getTopicId).collect(Collectors.toSet());
        assertEquals(topicIds, withLesson);
    }

    @Test
    @DisplayName("Lekcje: 5–8 kroków, każdy z tytułem, treścią i przykładami kodu")
    void lessonStepsAreComplete()
    {
        for (Lesson l : lessons) {
            assertTrue(l.getStepCount() >= 5 && l.getStepCount() <= 8, l.getId() + ": " + l.getStepCount());
            assertEquals(l.getSteps().size(), l.getStepCount());
            for (Lesson.LessonStep s : l.getSteps()) {
                assertFalse(s.getTitle().isBlank(), l.getId());
                assertFalse(s.getContent().isBlank(), l.getId() + "/" + s.getTitle());
                for (Lesson.CodeExample ex : s.getCodeExamples())
                    assertFalse(ex.code().isBlank(), l.getId() + "/" + s.getTitle());
            }
        }
    }

    @Test
    @DisplayName("Lekcje: sectionId kroków są unikalne i zaczynają się od id tematu")
    void sectionIdsAreUniqueAndPrefixed()
    {
        List<String> sectionIds = new ArrayList<>();
        for (Lesson l : lessons)
            for (Lesson.LessonStep s : l.getSteps()) {
                assertNotNull(s.getSectionId(), l.getId() + "/" + s.getTitle());
                assertTrue(s.getSectionId().startsWith(l.getTopicId() + "-"), s.getSectionId());
                sectionIds.add(s.getSectionId());
            }
        assertUnique(sectionIds, "sectionId");
    }

    @Test
    @DisplayName("Zadania: 390 quizów i 69 zadań z kodem, unikalne id")
    void exerciseCountsAndIds()
    {
        assertEquals(QUIZ_COUNT, quizzes().size());
        assertEquals(CODE_COUNT, codeExercises().size());
        assertUnique(exercises.stream().map(Exercise::getId).toList(), "id zadań");
    }

    @Test
    @DisplayName("Zadania: trudność 1–3, niepusta treść, istniejący temat i lekcja tego tematu")
    void exercisesReferenceLessonsAndTopics()
    {
        Set<String> topicIds = topics.stream().map(Topic::getId).collect(Collectors.toSet());
        for (Exercise e : exercises) {
            assertTrue(e.getDifficulty() >= 1 && e.getDifficulty() <= 3, e.getId());
            assertFalse(e.getContent().isBlank(), e.getId());
            assertTrue(topicIds.contains(e.getTopicId()), e.getId());
            Lesson lesson = lessonsById.get(e.getLessonId());
            assertNotNull(lesson, e.getId() + " -> " + e.getLessonId());
            assertEquals(lesson.getTopicId(), e.getTopicId(), e.getId());
            assertNotNull(e.getErrorTags(), e.getId());
        }
    }

    @Test
    @DisplayName("Zadania: każdy poziom trudności występuje")
    void everyDifficultyIsUsed()
    {
        assertEquals(Set.of(1, 2, 3), exercises.stream().map(Exercise::getDifficulty).collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("Zadania: sectionId wskazuje krok w lekcji tego zadania")
    void exerciseSectionsBelongToTheirLesson()
    {
        Map<String, String> lessonBySection = new HashMap<>();
        for (Lesson l : lessons)
            for (Lesson.LessonStep s : l.getSteps()) lessonBySection.put(s.getSectionId(), l.getId());
        for (JsonElement el : raw("exercises.json")) {
            JsonObject o = el.getAsJsonObject();
            String id = o.get("id").getAsString();
            String section = o.get("sectionId").getAsString();
            assertEquals(o.get("lessonId").getAsString(), lessonBySection.get(section), id + " -> " + section);
        }
    }

    @Test
    @DisplayName("Quizy: co najmniej 2 różne opcje i dokładnie jedna poprawna")
    void quizOptionsContainExactlyOneCorrectAnswer()
    {
        for (QuizExercise q : quizzes()) {
            List<String> options = q.getOptions();
            assertTrue(options.size() >= 2, q.getId());
            assertUnique(options, q.getId() + " opcje");
            assertFalse(q.getCorrectAnswer().isBlank(), q.getId());
            assertEquals(1, options.stream().filter(q::checkAnswer).count(), q.getId());
        }
    }

    @Test
    @DisplayName("Quizy: checkAnswer akceptuje poprawną odpowiedź, także z odstępami")
    void quizAcceptsCorrectAnswer()
    {
        for (QuizExercise q : quizzes()) {
            assertTrue(q.checkAnswer(q.getCorrectAnswer()), q.getId());
            assertTrue(q.checkAnswer("  " + q.getCorrectAnswer() + "\t"), q.getId());
        }
    }

    @Test
    @DisplayName("Quizy: checkAnswer odrzuca błędne opcje, null i pusty tekst")
    void quizRejectsWrongAnswers()
    {
        for (QuizExercise q : quizzes()) {
            for (String option : q.getOptions())
                if (!option.equals(q.getCorrectAnswer())) assertFalse(q.checkAnswer(option), q.getId() + ": " + option);
            assertFalse(q.checkAnswer(null), q.getId());
            assertFalse(q.checkAnswer(""), q.getId());
        }
    }

    @Test
    @DisplayName("Quizy o wielkości liter: opcja różniąca się tylko wielkością liter jest błędna")
    void caseOnlyDifferentOptionIsWrong()
    {
        Map<String, QuizExercise> byId = quizzes().stream().collect(Collectors.toMap(Exercise::getId, Function.identity()));
        QuizExercise naming = byId.get("q-intro-8");
        assertTrue(naming.checkAnswer("wiekUcznia"));
        assertFalse(naming.checkAnswer("WiekUcznia"));
        QuizExercise bool = byId.get("q-basics-17");
        assertTrue(bool.checkAnswer("TRUE"));
        assertFalse(bool.checkAnswer("True"));
        assertFalse(bool.checkAnswer("true"));
    }

    @Test
    @DisplayName("Zadania z kodem: kod startowy, testy i podpowiedź są niepuste")
    void codeExercisesAreComplete()
    {
        for (CodeExercise c : codeExercises()) {
            assertFalse(c.getStarterCode().isBlank(), c.getId());
            assertFalse(c.getTestCode().isBlank(), c.getId());
            assertFalse(c.getHint().isBlank(), c.getId());
        }
    }

    @Test
    @DisplayName("Każda lekcja ma co najmniej 4 zadania z kodem")
    void everyLessonHasCodeExercises()
    {
        Map<String, Long> perLesson = codeExercises().stream().collect(Collectors.groupingBy(Exercise::getLessonId, Collectors.counting()));
        for (Lesson l : lessons) assertTrue(perLesson.getOrDefault(l.getId(), 0L) >= 4, l.getId());
    }

    @Test
    @DisplayName("loadCodeExercises zwraca wszystkie i tylko zadania z kodem")
    void loadCodeExercisesReturnsOnlyCode()
    {
        List<CodeExercise> code = storage.loadCodeExercises();
        assertEquals(CODE_COUNT, code.size());
        assertEquals(codeExercises().stream().map(Exercise::getId).toList(), code.stream().map(Exercise::getId).toList());
    }

    @Test
    @DisplayName("loadQuizExercisesForLesson zwraca quizy tematu lekcji")
    void quizzesForLessonMatchLessonTopic()
    {
        for (Lesson l : lessons) {
            List<QuizExercise> forLesson = storage.loadQuizExercisesForLesson(l.getId());
            assertFalse(forLesson.isEmpty(), l.getId());
            for (QuizExercise q : forLesson) assertEquals(l.getTopicId(), q.getTopicId(), q.getId());
            long expected = quizzes().stream().filter(q -> q.getTopicId().equals(l.getTopicId())).count();
            assertEquals(expected, forLesson.size(), l.getId());
        }
    }

    @Test
    @DisplayName("loadQuizExercisesForLesson dla nieznanej lekcji zwraca pustą listę")
    void quizzesForUnknownLessonAreEmpty()
    {
        assertTrue(storage.loadQuizExercisesForLesson("nie-ma-takiej-lekcji").isEmpty());
    }

    @Test
    @DisplayName("Pliki JSON nie zawierają nieznanych pól")
    void jsonFilesHaveOnlyKnownKeys()
    {
        Set<String> topicKeys = Set.of("id", "name", "description", "order", "lessonIds");
        Set<String> lessonKeys = Set.of("id", "title", "topicId", "steps");
        Set<String> stepKeys = Set.of("title", "content", "sectionId", "codeExamples");
        Set<String> exampleKeys = Set.of("description", "code");
        Set<String> quizKeys = Set.of("id", "type", "topicId", "lessonId", "difficulty", "content", "sectionId", "options", "correctAnswer");
        Set<String> codeKeys = Set.of("id", "type", "topicId", "lessonId", "difficulty", "content", "sectionId", "starterCode", "testCode", "hint");

        for (JsonElement t : raw("topics.json")) assertEquals(topicKeys, keys(t));
        for (JsonElement l : raw("lessons.json")) {
            assertEquals(lessonKeys, keys(l));
            for (JsonElement s : l.getAsJsonObject().getAsJsonArray("steps")) {
                assertEquals(stepKeys, keys(s));
                for (JsonElement ex : s.getAsJsonObject().getAsJsonArray("codeExamples")) assertEquals(exampleKeys, keys(ex));
            }
        }
        for (JsonElement e : raw("exercises.json")) {
            String type = e.getAsJsonObject().get("type").getAsString();
            String id = e.getAsJsonObject().get("id").getAsString();
            switch (type) {
                case "quiz" -> assertEquals(quizKeys, keys(e), id);
                case "code" -> assertEquals(codeKeys, keys(e), id);
                default -> fail(id + ": nieznany typ " + type);
            }
        }
    }

    @Test
    @DisplayName("Zadania odwołują się tylko do data/files/input i data/files/output")
    void exercisesUseOnlyKnownFileDirectories()
    {
        Pattern dir = Pattern.compile("data/files/(\\w+)/");
        for (CodeExercise c : codeExercises()) {
            Matcher m = dir.matcher(c.getContent() + c.getStarterCode() + c.getTestCode() + c.getHint());
            while (m.find()) assertTrue(Set.of("input", "output").contains(m.group(1)), c.getId() + ": " + m.group());
        }
    }

    @Test
    @DisplayName("Każdy plik wejściowy, do którego odwołują się zadania, istnieje w zasobach")
    void referencedInputFilesExist()
    {
        Pattern input = Pattern.compile(WorkspaceFiles.INPUT_RELATIVE + "/([\\w.]+)");
        Set<String> referenced = new TreeSet<>();
        for (Exercise e : exercises) {
            String text = e.getContent();
            if (e instanceof CodeExercise c) text += c.getStarterCode() + c.getTestCode() + c.getHint();
            Matcher m = input.matcher(text);
            while (m.find()) referenced.add(m.group(1));
        }
        assertFalse(referenced.isEmpty());
        assertTrue(WorkspaceFiles.INPUT_FILES.containsAll(referenced), referenced.toString());
    }

    @Test
    @DisplayName("Wszystkie pliki z WorkspaceFiles.INPUT_FILES są w zasobach i nie są puste")
    void declaredInputFilesExistAsResources() throws IOException
    {
        for (String name : WorkspaceFiles.INPUT_FILES)
            try (InputStream in = WorkspaceFiles.class.getResourceAsStream("/content/files/input/" + name)) {
                assertNotNull(in, name);
                assertTrue(in.readAllBytes().length > 0, name);
            }
    }
}
