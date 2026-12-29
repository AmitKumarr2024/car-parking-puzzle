import { Car } from "./car.js";

export const BOARD_SIZE = 6;
export const TARGET_CAR_ID = "red";
export const EXIT_ROW = 2;

export function createLevel() {
  return [
    new Car({ id: "red", row: 2, column: 0, length: 2, orientation: "horizontal", color: "red" }),
    new Car({ id: "blue", row: 1, column: 2, length: 2, orientation: "vertical", color: "blue" }),
    new Car({ id: "orange", row: 0, column: 4, length: 2, orientation: "horizontal", color: "orange" }),
    new Car({ id: "green", row: 3, column: 5, length: 2, orientation: "vertical", color: "green" }),
    new Car({ id: "purple", row: 4, column: 0, length: 2, orientation: "vertical", color: "purple" }),
    new Car({ id: "yellow", row: 5, column: 3, length: 2, orientation: "horizontal", color: "yellow" }),
    new Car({ id: "pink", row: 3, column: 1, length: 2, orientation: "horizontal", color: "pink" })
  ];
}
