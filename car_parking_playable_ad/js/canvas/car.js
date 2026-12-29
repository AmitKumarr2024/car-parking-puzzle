export class Car {
  constructor({ id, row, column, length, orientation, color }) {
    this.id = id;
    this.row = row;
    this.column = column;
    this.length = length;
    this.orientation = orientation;
    this.isHorizontal = orientation === "horizontal";
    this.color = color;
    this.sprite = `car_${color}_top.png`;
  }
}
