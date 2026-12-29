import { Renderer } from "./canvas/renderer.js";
import { GameLoop } from "./canvas/game-loop.js";
import { InputHandler } from "./canvas/input-handler.js";
import { createLevel, BOARD_SIZE, TARGET_CAR_ID, EXIT_ROW } from "./canvas/level.js";
import { puzzleComplete } from "./canvas/collision.js";

export class GameController {
  constructor(canvas, state, ui, onVictory) {
    this.canvas = canvas;
    this.state = state;
    this.ui = ui;
    this.onVictory = onVictory;
    this.renderer = new Renderer(canvas);
    this.cars = [];
    this.selectedId = null;
    this.loop = new GameLoop(() => this.renderer.draw(this.cars, this.selectedId));
    this.input = new InputHandler(
      canvas,
      () => this.renderer.geometry,
      () => this.cars,
      (cars) => {
        this.cars = cars;
      },
      (id) => {
        this.selectedId = id;
      },
      (id, origin) => this.commitMove(id, origin),
      BOARD_SIZE
    );
    this.resizeObserver = new ResizeObserver(() => {
      this.renderer.resize();
      this.renderer.draw(this.cars, this.selectedId);
    });
    this.resizeObserver.observe(canvas);
    window.addEventListener("resize", () => {
      this.renderer.resize();
      this.renderer.draw(this.cars, this.selectedId);
    }, { passive: true });
  }

  async load() {
    await this.renderer.loadAssets();
  }

  startLevel() {
    this.loop.stop();
    this.state.moves = 0;
    this.state.isGameCompleted = false;
    this.state.isPaused = false;
    this.cars = createLevel();
    this.selectedId = null;
    this.ui.setMoves(0);
    this.renderer.resize();
    this.renderer.draw(this.cars, this.selectedId);
    this.input.enabled = true;
    this.loop.start();
  }

  commitMove(id, origin) {
    const car = this.cars.find((item) => item.id === id);
    const axis = car.isHorizontal ? "column" : "row";
    if (origin[axis] !== car[axis]) {
      this.state.moves += 1;
      this.ui.setMoves(this.state.moves);
    }
    this.selectedId = null;
    this.renderer.draw(this.cars, this.selectedId);
    if (puzzleComplete(this.cars, TARGET_CAR_ID, BOARD_SIZE, EXIT_ROW)) {
      this.input.enabled = false;
      this.loop.stop();
      this.onVictory(this.state.moves);
    }
  }

  pause() {
    this.input.enabled = false;
    this.loop.stop();
  }

  resume() {
    if (this.state.isGameCompleted) return;
    this.input.enabled = true;
    this.loop.start();
  }

  stop() {
    this.input.enabled = false;
    this.loop.stop();
  }
}
