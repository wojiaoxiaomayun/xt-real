package dev.xt.real;

import org.junit.Test;
import static org.junit.Assert.*;

public class TripleTapTest {
    @Test public void noCrossViewOrWindowOrSlowSequence() {
        TripleTap t = new TripleTap();
        assertFalse(t.click(1, 22, 100));
        assertFalse(t.click(1, 22, 200));
        assertFalse(t.click(1, 23, 300));
        assertFalse(t.click(2, 23, 400));
        assertFalse(t.click(2, 23, 500));
        assertFalse(t.click(2, 23, 1200));
        assertFalse(t.click(2, 23, 1210));
        assertFalse(t.click(2, 23, 1400));
        assertTrue(t.click(2, 23, 1650));
        assertFalse(t.click(2, 23, 1800));
    }
}
