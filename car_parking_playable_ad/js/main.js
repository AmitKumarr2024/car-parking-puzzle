import { AppState } from "./app-state.js";
import { ScreenManager } from "./screen-manager.js";
import { UiController } from "./ui-controller.js";
import { GameController } from "./game-controller.js";
import { AdController } from "./ad/ad-controller.js";

const root = document.querySelector("#game-shell");
const state = new AppState();
const screens = new ScreenManager(root);
const ui = new UiController(root);
const game = new GameController(document.querySelector("#game-canvas"), state, ui, (moves) => {
  state.transition("victory");
  screens.show("victory");
  ui.setMoves(moves);
});
const ads = new AdController(ui);

function show(screen) {
  state.transition(screen);
  screens.show(screen);
}

function startGame() {
  show("game");
  game.startLevel();
}

ui.bind({
  "open-levels": () => show("levels"),
  "open-tutorial": () => show("tutorial"),
  "skip-tutorial": startGame,
  "start-game": startGame,
  "back-levels": () => show("levels"),
  pause: () => {
    if (state.currentScreen !== "game") return;
    game.pause();
    show("pause");
  },
  resume: () => {
    show("game");
    game.resume();
  },
  restart: startGame,
  replay: startGame,
  "go-home": () => {
    game.stop();
    ui.setAdStatus("");
    show("home");
  },
  install: () => ads.install()
});

game.load().then(() => {
  game.renderer.resize();
  game.renderer.draw([], null);
}).catch((error) => {
  console.error(error);
  ui.showError(error);
});
