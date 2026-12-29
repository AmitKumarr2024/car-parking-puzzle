export class ScreenManager {
  constructor(root) {
    this.root = root;
    this.screens = [...root.querySelectorAll("[data-screen]")];
    this.pauseOverlay = root.querySelector('[data-overlay="pause"]');
  }

  show(screenName) {
    if (screenName === "pause") {
      this.screens.forEach((screen) => {
        const active = screen.dataset.screen === "game";
        screen.hidden = !active;
        screen.classList.toggle("is-active", active);
      });
      this.pauseOverlay.hidden = false;
      return;
    }

    this.pauseOverlay.hidden = true;
    this.screens.forEach((screen) => {
      const active = screen.dataset.screen === screenName;
      screen.hidden = !active;
      screen.classList.toggle("is-active", active);
    });
  }
}
