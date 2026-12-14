package org.abueloos.os;

import java.util.Locale;

/** Locale for the pure Java speech and intent rules. Spanish is the fallback. */
final class Language {
    private static final Locale SPAIN = new Locale("es", "ES");
    private static volatile Locale current = SPAIN;

    private Language() {}
    static void select(String code) { current = "it".equals(code) ? Locale.ITALY : SPAIN; }
    static Locale locale() { return current; }
    static String pick(String es, String it) { return italian() ? it : es; }
    static boolean italian() { return current.equals(Locale.ITALY); }
}
