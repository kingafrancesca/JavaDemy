package pl.javademy.client.learning.sm2;

/**
 * Ocena fiszki wybierana przez ucznia jednym z trzech przycisków.
 * Każda ocena odpowiada jakości odpowiedzi {@code q} w skali 0–5 algorytmu SM-2.
 * <ul>
 *     <li>{@link #DONT_KNOW} (q = 1): powtórki zaczynają się od nowa, współczynnik łatwości się nie zmienia,</li>
 *     <li>{@link #HARD} (q = 3): odpowiedź poprawna z trudem, współczynnik łatwości spada o 0,14,</li>
 *     <li>{@link #KNOW} (q = 5): odpowiedź pewna, współczynnik łatwości rośnie o 0,1.</li>
 * </ul>
 */
public enum FlashcardGrade
{
    /** „Nie wiem”. */
    DONT_KNOW(1),
    /** „Wiem, z trudem”. */
    HARD(3),
    /** „Wiem”. */
    KNOW(5);

    private final int quality;

    FlashcardGrade(int quality)
    {
        this.quality = quality;
    }

    /**
     * Zwraca jakość odpowiedzi w skali SM-2.
     *
     * @return wartość q z przedziału 0–5
     */
    public int quality()
    {
        return quality;
    }
}
