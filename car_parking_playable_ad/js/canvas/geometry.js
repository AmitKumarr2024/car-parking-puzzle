export class BoardGeometry {
  constructor(width, height, boardSize) {
    this.width = width;
    this.height = height;
    this.boardSize = boardSize;
    this.size = Math.max(0, Math.min(width * 0.94, height * 0.91));
    this.cellSize = this.size / boardSize;
    this.left = (width - this.size) / 2;
    this.top = (height - this.size) / 2;
  }

  screenToBoard(clientX, clientY, canvasRect) {
    const localX = (clientX - canvasRect.left) * (this.width / canvasRect.width);
    const localY = (clientY - canvasRect.top) * (this.height / canvasRect.height);
    return {
      column: (localX - this.left) / this.cellSize,
      row: (localY - this.top) / this.cellSize
    };
  }

  cellCenter(column, row) {
    return {
      x: this.left + (column + 0.5) * this.cellSize,
      y: this.top + (row + 0.5) * this.cellSize
    };
  }

  vehicleCenter(car) {
    return this.cellCenter(
      car.column + (car.isHorizontal ? (car.length - 1) / 2 : 0),
      car.row + (car.isHorizontal ? 0 : (car.length - 1) / 2)
    );
  }

  containsCarPoint(car, point) {
    const right = car.column + (car.isHorizontal ? car.length : 1);
    const bottom = car.row + (car.isHorizontal ? 1 : car.length);
    return point.column >= car.column && point.column <= right
      && point.row >= car.row && point.row <= bottom;
  }
}
