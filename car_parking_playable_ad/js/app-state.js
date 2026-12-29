export class AppState {
  constructor() {
    this.currentScreen = "home";
    this.currentLevel = 1;
    this.moves = 0;
    this.isPaused = false;
    this.isGameCompleted = false;
  }

  transition(screen) {
    this.currentScreen = screen;
    this.isPaused = screen === "pause";
    this.isGameCompleted = screen === "victory";
  }
}
