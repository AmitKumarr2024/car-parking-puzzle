export class UiController {
  constructor(root) {
    this.root = root;
    this.actions = {};
    this.status = root.querySelector("#ad-status");
    this.error = root.querySelector("#app-error");
    this.moves = root.querySelector("#hud-moves");
    this.victoryMoves = root.querySelector("#victory-moves");
    root.addEventListener("click", (event) => {
      const button = event.target.closest("[data-action]");
      if (!button) return;
      const action = this.actions[button.dataset.action];
      if (action) action();
    });
  }

  bind(actions) {
    this.actions = actions;
  }

  setMoves(moves) {
    this.moves.textContent = String(moves);
    this.victoryMoves.textContent = String(moves);
  }

  setAdStatus(message) {
    this.status.textContent = message;
  }

  showError(error) {
    this.error.textContent = `Unable to load the game: ${error.message}`;
    this.error.hidden = false;
  }
}
