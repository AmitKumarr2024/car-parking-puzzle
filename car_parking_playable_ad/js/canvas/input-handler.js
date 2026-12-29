import { moveCarTo } from "./collision.js";

export class InputHandler {
  constructor(canvas, getGeometry, getCars, setCars, onSelect, onCommit, boardSize) {
    this.canvas = canvas;
    this.getGeometry = getGeometry;
    this.getCars = getCars;
    this.setCars = setCars;
    this.onSelect = onSelect;
    this.onCommit = onCommit;
    this.boardSize = boardSize;
    this.enabled = false;
    this.drag = null;

    canvas.addEventListener("pointerdown", (event) => this.pointerDown(event));
    canvas.addEventListener("pointermove", (event) => this.pointerMove(event));
    canvas.addEventListener("pointerup", (event) => this.pointerUp(event));
    canvas.addEventListener("pointercancel", (event) => this.pointerUp(event));
  }

  pointFromEvent(event) {
    return this.getGeometry().screenToBoard(
      event.clientX,
      event.clientY,
      this.canvas.getBoundingClientRect()
    );
  }

  pointerDown(event) {
    if (!this.enabled || (event.pointerType === "mouse" && event.button !== 0)) return;
    const point = this.pointFromEvent(event);
    const cars = this.getCars();
    const car = [...cars].reverse().find((item) => this.getGeometry().containsCarPoint(item, point));
    if (!car) return;
    event.preventDefault();
    this.drag = {
      id: car.id,
      origin: { row: car.row, column: car.column },
      startAxis: car.isHorizontal ? point.column : point.row
    };
    this.onSelect(car.id);
    this.canvas.setPointerCapture(event.pointerId);
  }

  pointerMove(event) {
    if (!this.enabled || !this.drag) return;
    event.preventDefault();
    const car = this.getCars().find((item) => item.id === this.drag.id);
    const point = this.pointFromEvent(event);
    const axis = car.isHorizontal ? "column" : "row";
    const pointerAxis = car.isHorizontal ? point.column : point.row;
    const requested = this.drag.origin[axis] + Math.round(pointerAxis - this.drag.startAxis);
    const result = moveCarTo(this.getCars(), car.id, requested, this.boardSize);
    this.setCars(result.cars);
  }

  pointerUp(event) {
    if (!this.drag) return;
    this.pointerMove(event);
    const drag = this.drag;
    this.drag = null;
    this.onCommit(drag.id, drag.origin);
    if (this.canvas.hasPointerCapture(event.pointerId)) this.canvas.releasePointerCapture(event.pointerId);
  }
}
