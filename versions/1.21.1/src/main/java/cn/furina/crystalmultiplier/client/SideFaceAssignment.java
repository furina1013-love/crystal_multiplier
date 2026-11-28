package cn.furina.crystalmultiplier.client;

import java.util.Random;

/**
 * Pure Java helper that decides which candidate texture each of the five non-front faces uses.
 *
 * <p>It is deliberately free of Minecraft classes: {@code tools/test_faces.py} compiles this file on
 * its own and checks the properties the machine relies on (all five faces filled, no repeats while
 * there are at least five candidates, repeats only when there are fewer, stable for a given seed).</p>
 */
public final class SideFaceAssignment {

    /** Number of faces that get a random crystal texture (up, down, east, west, south). */
    public static final int FACE_COUNT = 5;

    private SideFaceAssignment() {
    }

    /**
     * Returns the candidate index used by each of the {@link #FACE_COUNT} faces.
     *
     * <p>The candidate list is shuffled deterministically from {@code seed} (Fisher-Yates, same
     * algorithm {@code java.util.Collections#shuffle} uses) and the first five entries are handed to
     * the faces. With fewer than five candidates the list wraps around, so a face may share a
     * texture - that is the intended "repeat when not enough crystal blocks exist" behaviour.</p>
     *
     * @param candidateCount number of distinct textures available, must be > 0
     * @param seed           seed for the shuffle
     * @return five indices into the candidate list
     */
    public static int[] faceOrder(int candidateCount, long seed) {
        if (candidateCount <= 0) {
            return new int[0];
        }
        int[] indices = new int[candidateCount];
        for (int i = 0; i < candidateCount; i++) {
            indices[i] = i;
        }
        Random random = new Random(seed);
        for (int i = candidateCount - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = indices[i];
            indices[i] = indices[j];
            indices[j] = swap;
        }
        int[] faces = new int[FACE_COUNT];
        for (int i = 0; i < FACE_COUNT; i++) {
            faces[i] = indices[i % candidateCount];
        }
        return faces;
    }
}
