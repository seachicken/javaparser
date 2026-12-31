package fixtures.java;
class Callbacks {
    private boolean changed() { return true; }
    Runnable first() { return new Runnable() { public void run() { changed(); } }; }
    Runnable second() { return new Runnable() { public void run() { changed(); } }; }
    void wildcards(java.util.List<?> any, java.util.List<? extends Number> upper,
                   java.util.List<? super Integer> lower) { }
    void controlFlow() {
        if (changed()) { }
        for (; changed(); ) { break; }
        try { } catch (RuntimeException e) { changed(); } finally { changed(); }
        boolean result = !changed() && changed();
    }
}
