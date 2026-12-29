export class GameLoop {
  constructor(render) {
    this.render = render;
    this.frame = 0;
    this.previousTime = 0;
    this.running = false;
    this.tick = this.tick.bind(this);
  }

  start() {
    if (this.running) return;
    this.running = true;
    this.previousTime = 0;
    this.frame = requestAnimationFrame(this.tick);
  }

  stop() {
    this.running = false;
    cancelAnimationFrame(this.frame);
    this.frame = 0;
    this.previousTime = 0;
  }

  tick(time) {
    if (!this.running) return;
    const delta = this.previousTime ? Math.min((time - this.previousTime) / 1000, 0.05) : 0;
    this.previousTime = time;
    this.render(delta);
    this.frame = requestAnimationFrame(this.tick);
  }
}
