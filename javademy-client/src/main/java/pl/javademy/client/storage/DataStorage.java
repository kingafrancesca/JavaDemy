package pl.javademy.client.storage;
import pl.javademy.client.app.AppPaths;
import pl.javademy.client.model.*;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Odpowiada za odczyt treści kursu i zapis historii prób uczniów.
 * Tematy, lekcje i zadania są tylko do odczytu i pochodzą z zasobów aplikacji
 * ({@code /content/*.json}). Historia prób jest zapisywana w plikach JSON
 * w katalogu {@link AppPaths#attemptsDir()}.
 */
public class DataStorage
{
    private static final String TOPICS_RESOURCE = "/content/topics.json";
    private static final String LESSONS_RESOURCE = "/content/lessons.json";
    private static final String EXERCISES_RESOURCE = "/content/exercises.json";

    private final Gson gson;
    private final Path attemptsDir;

    /**
     * Rejestruje deserializery Gson i tworzy katalog historii prób, jeśli jeszcze nie istnieje.
     */
    public DataStorage()
    {
        this.gson = new GsonBuilder().setPrettyPrinting().registerTypeAdapter(Exercise.class, new ExerciseDeserializer()).registerTypeAdapter(Lesson.class,     new LessonDeserializer()).create();
        this.attemptsDir = AppPaths.attemptsDir();
        createDirectoriesIfNotExist();
    }

    private void createDirectoriesIfNotExist()
    {
        try {
            Files.createDirectories(attemptsDir);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można utworzyć folderów na dane", e);
        }
    }

    /**
     * Wczytuje listę tematów z zasobów aplikacji.
     *
     * @return lista tematów.
     */
    public List<Topic> loadTopics()
    {
        Type type = new TypeToken<List<Topic>>(){}.getType();
        return loadFromResource(TOPICS_RESOURCE, type);
    }

    /**
     * Wczytuje listę lekcji z zasobów aplikacji.
     *
     * @return lista lekcji.
     */
    public List<Lesson> loadLessons()
    {
        Type type = new TypeToken<List<Lesson>>(){}.getType();
        return loadFromResource(LESSONS_RESOURCE, type);
    }

    /**
     * Wczytuje wszystkie zadania z zasobów aplikacji.
     *
     * @return lista wszystkich zadań.
     */
    public List<Exercise> loadExercises()
    {
        Type type = new TypeToken<List<Exercise>>(){}.getType();
        return loadFromResource(EXERCISES_RESOURCE, type);
    }

    /**
     * Wczytuje tylko zadania kodowe.
     *
     * @return lista zadań typu {@link CodeExercise}.
     */
    public List<CodeExercise> loadCodeExercises()
    {
        List<CodeExercise> result = new ArrayList<>();
        for (Exercise ex : loadExercises())
            if (ex instanceof CodeExercise ce) result.add(ce);
        return result;
    }

    /**
     * Wczytuje quizy należące do lekcji o podanym identyfikatorze.
     * Wyszukuje quizy po topicId lekcji.
     *
     * @param lessonId identyfikator lekcji
     * @return lista quizów należących do tematu tej lekcji.
     */
    public List<QuizExercise> loadQuizExercisesForLesson(String lessonId) {
        List<Lesson> lessons = loadLessons();
        String topicId = null;
        for (Lesson l : lessons)
            if (lessonId.equals(l.getId())) { topicId = l.getTopicId(); break; }
        if (topicId == null) return new ArrayList<>();
        final String tid = topicId;
        List<QuizExercise> result = new ArrayList<>();
        for (Exercise ex : loadExercises())
            if (ex instanceof QuizExercise qe && tid.equals(qe.getTopicId())) result.add(qe);
        return result;
    }

    /**
     * Zapisuje historię prób ucznia do pliku JSON.
     *
     * @param login    login ucznia
     * @param attempts lista prób do zapisania
     */
    public void saveAttempts(String login, List<AttemptLog> attempts)
    {
        saveToFile(attemptsFile(login), attempts);
    }

    /**
     * Wczytuje historię prób ucznia z pliku JSON.
     *
     * @param login login ucznia
     * @return lista prób lub pusta lista, jeśli brak historii.
     */
    public List<AttemptLog> loadAttempts(String login)
    {
        Type type = new TypeToken<List<AttemptLog>>(){}.getType();
        return loadFromFile(attemptsFile(login), type);
    }

    private Path attemptsFile(String login)
    {
        return attemptsDir.resolve(login + "_attempts.json");
    }

    private void saveToFile(Path filePath, Object data)
    {
        try (Writer writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            gson.toJson(data, writer);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można zapisać: " + filePath, e);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T loadFromFile(Path filePath, Type type)
    {
        if (!Files.exists(filePath)) return (T) new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            return gson.fromJson(reader, type);
        }
        catch (IOException e) {
            throw new RuntimeException("Nie można wczytać: " + filePath, e);
        }
    }

    private <T> T loadFromResource(String resource, Type type)
    {
        InputStream stream = DataStorage.class.getResourceAsStream(resource);
        if (stream == null) throw new IllegalStateException("Brak zasobu z treściami: " + resource);
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return gson.fromJson(reader, type);
        }
        catch (IOException e) {
            throw new UncheckedIOException("Nie można wczytać zasobu: " + resource, e);
        }
    }

    private static class ExerciseDeserializer implements JsonDeserializer<Exercise> {
        @Override
        public Exercise deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext ctx) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();

            String id = str(o, "id");
            String content = str(o, "content");
            String topicId = str(o, "topicId");
            String lessonId = str(o, "lessonId");
            int    difficulty = o.has("difficulty") ? o.get("difficulty").getAsInt() : 1;
            String type = str(o, "type");

            String[] errorTags = new String[0];
            if (o.has("errorTags") && o.get("errorTags").isJsonArray()) {
                JsonArray arr = o.getAsJsonArray("errorTags");
                errorTags = new String[arr.size()];
                for (int i = 0; i < arr.size(); i++)
                    errorTags[i] = arr.get(i).getAsString();
            }

            if ("code".equals(type)) {
                String starterCode = str(o, "starterCode");
                String testCode = str(o, "testCode");
                String hint = str(o, "hint");
                return new CodeExercise(id, content, topicId, lessonId, difficulty, errorTags, starterCode, testCode, null, hint);
            }
            else {
                List<String> options = new ArrayList<>();
                if (o.has("options") && o.get("options").isJsonArray())
                    for (JsonElement el : o.getAsJsonArray("options"))
                        options.add(el.getAsString());

                String correctAnswer = str(o, "correctAnswer");
                return new QuizExercise(id, content, topicId, lessonId, difficulty, errorTags, options, correctAnswer);
            }
        }

        private String str(JsonObject o, String key) {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
        }
    }

    private static class LessonDeserializer implements JsonDeserializer<Lesson>
    {
        @Override
        public Lesson deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext ctx) throws JsonParseException
        {
            JsonObject o = json.getAsJsonObject();
            String id = str(o, "id");
            String title = str(o, "title");
            String topicId = str(o, "topicId");

            Lesson lesson = new Lesson(id, title, topicId);

            if (o.has("steps") && o.get("steps").isJsonArray()) {
                for (JsonElement stepEl : o.getAsJsonArray("steps")) {
                    JsonObject s = stepEl.getAsJsonObject();
                    String stepTitle = str(s, "title");
                    String stepContent = str(s, "content");
                    String sectionId = str(s, "sectionId");

                    List<Lesson.CodeExample> examples = new ArrayList<>();
                    if (s.has("codeExamples") && s.get("codeExamples").isJsonArray()) {
                        for (JsonElement exEl : s.getAsJsonArray("codeExamples")) {
                            JsonObject ex  = exEl.getAsJsonObject();
                            String desc = str(ex, "description");
                            String code = str(ex, "code");
                            examples.add(new Lesson.CodeExample(desc, code));
                        }
                    }
                    else if (s.has("codeExample") && !s.get("codeExample").isJsonNull()) {
                        String code = s.get("codeExample").getAsString();
                        if (!code.isBlank()) examples.add(new Lesson.CodeExample("", code));
                    }

                    Lesson.LessonStep newStep = new Lesson.LessonStep(stepTitle, stepContent, examples);
                    if (!sectionId.isBlank()) newStep.setSectionId(sectionId);
                    lesson.addStep(newStep);
                }
            }
            return lesson;
        }

        private String str(JsonObject o, String key)
        {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
        }
    }
}
