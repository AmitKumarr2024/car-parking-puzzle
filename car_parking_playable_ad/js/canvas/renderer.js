import { BOARD_SIZE, EXIT_ROW } from "./level.js";
import { BoardGeometry } from "./geometry.js";

const IMAGE_PATHS = [
  ...["blue", "green", "orange", "pink", "purple", "red", "yellow"].map((color) => `cars/car_${color}_top.png`),
  "ui/parking_exit_marker.png",
  "backgrounds/bush.png",
  "backgrounds/hedge.png",
  "backgrounds/rocks.png",
  "backgrounds/street_lamp.png"
];

export class Renderer {
  constructor(canvas) {
    this.canvas = canvas;
    this.context = canvas.getContext("2d", { alpha: false });
    this.images = new Map();
    this.geometry = new BoardGeometry(1, 1, BOARD_SIZE);
    this.pixelRatio = 1;
  }

  async loadAssets() {
    await Promise.all(IMAGE_PATHS.map((path) => new Promise((resolve, reject) => {
      const image = new Image();
      image.onload = () => {
        this.images.set(path.split("/").pop(), image);
        resolve();
      };
      image.onerror = () => reject(new Error(`Missing image asset: ${path}`));
      image.src = `assets/${path}`;
    })));
  }

  resize() {
    const bounds = this.canvas.getBoundingClientRect();
    if (!bounds.width || !bounds.height) return;
    this.pixelRatio = Math.max(1, Math.min(window.devicePixelRatio || 1, 3));
    this.canvas.width = Math.round(bounds.width * this.pixelRatio);
    this.canvas.height = Math.round(bounds.height * this.pixelRatio);
    this.context.setTransform(this.pixelRatio, 0, 0, this.pixelRatio, 0, 0);
    this.geometry = new BoardGeometry(bounds.width, bounds.height, BOARD_SIZE);
  }

  draw(cars, selectedId) {
    const { context: ctx, geometry: g } = this;
    ctx.setTransform(this.pixelRatio, 0, 0, this.pixelRatio, 0, 0);
    ctx.clearRect(0, 0, g.width, g.height);
    ctx.fillStyle = "#142238";
    ctx.fillRect(0, 0, g.width, g.height);

    this.drawBoard(ctx, g);
    for (const car of cars) this.drawCar(ctx, g, car, car.id === selectedId);
  }

  drawBoard(ctx, g) {
    const size = g.size;
    const exitY = g.top + (EXIT_ROW + 0.5) * g.cellSize;
    ctx.save();
    ctx.shadowColor = "rgba(0, 0, 0, .4)";
    ctx.shadowBlur = g.cellSize * 0.22;
    ctx.fillStyle = "#26354a";
    this.roundRect(ctx, g.left, g.top, size, size, g.cellSize * 0.14);
    ctx.fill();
    ctx.restore();

    ctx.save();
    ctx.beginPath();
    this.roundRect(ctx, g.left + 2, g.top + 2, size - 4, size - 4, g.cellSize * 0.12);
    ctx.clip();
    for (let row = 0; row < BOARD_SIZE; row += 1) {
      for (let column = 0; column < BOARD_SIZE; column += 1) {
        const x = g.left + column * g.cellSize;
        const y = g.top + row * g.cellSize;
        ctx.fillStyle = (row + column) % 2 ? "#35445a" : "#304056";
        ctx.fillRect(x + 1, y + 1, g.cellSize - 2, g.cellSize - 2);
        ctx.strokeStyle = "rgba(215, 228, 245, .2)";
        ctx.lineWidth = Math.max(1, g.cellSize * 0.018);
        ctx.setLineDash([g.cellSize * 0.08, g.cellSize * 0.055]);
        ctx.strokeRect(x + g.cellSize * 0.12, y + g.cellSize * 0.1, g.cellSize * 0.76, g.cellSize * 0.8);
      }
    }
    ctx.restore();

    ctx.save();
    ctx.strokeStyle = "#8fa1b9";
    ctx.lineWidth = Math.max(3, g.cellSize * 0.075);
    ctx.lineCap = "round";
    ctx.setLineDash([]);
    ctx.beginPath();
    ctx.moveTo(g.left, g.top);
    ctx.lineTo(g.left + size, g.top);
    ctx.moveTo(g.left, g.top);
    ctx.lineTo(g.left, g.top + size);
    ctx.moveTo(g.left, g.top + size);
    ctx.lineTo(g.left + size, g.top + size);
    const openingTop = exitY - g.cellSize * 0.49;
    const openingBottom = exitY + g.cellSize * 0.49;
    ctx.moveTo(g.left + size, g.top);
    ctx.lineTo(g.left + size, openingTop);
    ctx.moveTo(g.left + size, openingBottom);
    ctx.lineTo(g.left + size, g.top + size);
    ctx.stroke();
    ctx.restore();

    const exit = this.images.get("parking_exit_marker.png");
    if (exit) {
      ctx.save();
      ctx.globalAlpha = 0.96;
      ctx.drawImage(exit, g.left + size - g.cellSize * 0.16, exitY - g.cellSize * 0.43, g.cellSize * 0.72, g.cellSize * 0.86);
      ctx.restore();
    }

    const bush = this.images.get("bush.png");
    if (bush) {
      ctx.globalAlpha = 0.92;
      ctx.drawImage(bush, g.left - g.cellSize * 0.08, g.top - g.cellSize * 0.19, g.cellSize * 0.72, g.cellSize * 0.48);
      ctx.drawImage(bush, g.left + size - g.cellSize * 0.62, g.top + size - g.cellSize * 0.22, g.cellSize * 0.7, g.cellSize * 0.48);
      ctx.globalAlpha = 1;
    }
    const hedge = this.images.get("hedge.png");
    const rocks = this.images.get("rocks.png");
    const lamp = this.images.get("street_lamp.png");
    if (hedge) ctx.drawImage(hedge, g.left + g.cellSize * 0.9, g.top - g.cellSize * 0.18, g.cellSize * 1.5, g.cellSize * 0.44);
    if (rocks) ctx.drawImage(rocks, g.left + size - g.cellSize * 0.9, g.top - g.cellSize * 0.2, g.cellSize * 0.75, g.cellSize * 0.52);
    if (lamp) ctx.drawImage(lamp, g.left - g.cellSize * 0.2, g.top + size - g.cellSize * 1.3, g.cellSize * 0.48, g.cellSize * 0.82);
  }

  drawCar(ctx, g, car, selected) {
    const image = this.images.get(car.sprite);
    if (!image) throw new Error(`Missing car sprite: ${car.sprite}`);
    const center = g.cellCenter(
      car.column + (car.isHorizontal ? car.length / 2 : 0.5),
      car.row + (car.isHorizontal ? 0.5 : car.length / 2)
    );
    const bodyWidth = g.cellSize * 0.76;
    const bodyHeight = g.cellSize * car.length * 0.91;
    ctx.save();
    ctx.translate(center.x, center.y);
    if (selected) {
      ctx.shadowColor = "rgba(255, 218, 102, .95)";
      ctx.shadowBlur = g.cellSize * 0.3;
      ctx.fillStyle = "rgba(255, 216, 91, .24)";
      this.roundRect(ctx, -bodyHeight * 0.51, -bodyWidth * 0.55, bodyHeight * 1.02, bodyWidth * 1.1, bodyWidth * 0.25);
      ctx.fill();
      ctx.shadowBlur = 0;
    }
    if (car.isHorizontal) ctx.rotate(Math.PI / 2);
    ctx.drawImage(image, -bodyWidth / 2, -bodyHeight / 2, bodyWidth, bodyHeight);
    ctx.restore();
  }

  roundRect(ctx, x, y, width, height, radius) {
    const r = Math.min(radius, width / 2, height / 2);
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.lineTo(x + width - r, y);
    ctx.quadraticCurveTo(x + width, y, x + width, y + r);
    ctx.lineTo(x + width, y + height - r);
    ctx.quadraticCurveTo(x + width, y + height, x + width - r, y + height);
    ctx.lineTo(x + r, y + height);
    ctx.quadraticCurveTo(x, y + height, x, y + height - r);
    ctx.lineTo(x, y + r);
    ctx.quadraticCurveTo(x, y, x + r, y);
    ctx.closePath();
  }
}
