package dev.ctrnf.testapp;
class GameInfo {
    static final String USA = "CUSA13795", EUROPE = "CUSA14876";
    String title = USA, problem = "";
    static GameInfo read(android.content.Context c) { return new GameInfo(); }
    boolean ready() { return true; }
    boolean inPlace() { return false; }
}
