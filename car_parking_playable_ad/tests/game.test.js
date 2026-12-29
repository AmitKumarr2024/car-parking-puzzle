import test from "node:test";
import assert from "node:assert/strict";
import { createLevel, BOARD_SIZE, TARGET_CAR_ID, EXIT_ROW } from "../js/canvas/level.js";
import { isLegalBoard, moveCarTo, puzzleComplete } from "../js/canvas/collision.js";

test("the authored level starts in bounds without overlaps", () => {
  assert.equal(isLegalBoard(createLevel(), BOARD_SIZE), true);
});

test("a horizontal car moves only in its row and stops before a blocker", () => {
  const cars = createLevel();
  const result = moveCarTo(cars, "pink", 4, BOARD_SIZE);
  const pink = result.cars.find((car) => car.id === "pink");
  assert.equal(pink.row, 3);
  assert.equal(pink.column, 3);
  assert.equal(result.position, 3);
  assert.equal(isLegalBoard(result.cars, BOARD_SIZE), true);
});

test("cars can move backwards one or more legal cells without changing their lane", () => {
  const cars = createLevel();
  const movedRight = moveCarTo(cars, "pink", 0, BOARD_SIZE);
  const movedBack = moveCarTo(movedRight.cars, "pink", 2, BOARD_SIZE);
  const pink = movedBack.cars.find((car) => car.id === "pink");
  assert.equal(pink.column, 2);
  assert.equal(pink.row, 3);
  assert.equal(isLegalBoard(movedBack.cars, BOARD_SIZE), true);
});

test("the level is solvable by clearing the pink blocker, sliding blue, then exiting red", () => {
  let cars = createLevel();
  cars = moveCarTo(cars, "pink", 0, BOARD_SIZE).cars;
  cars = moveCarTo(cars, "blue", 3, BOARD_SIZE).cars;
  cars = moveCarTo(cars, TARGET_CAR_ID, 4, BOARD_SIZE).cars;
  assert.equal(isLegalBoard(cars, BOARD_SIZE), true);
  assert.equal(puzzleComplete(cars, TARGET_CAR_ID, BOARD_SIZE, EXIT_ROW), true);
});

test("completion is not reported while the exit row is blocked", () => {
  assert.equal(puzzleComplete(createLevel(), TARGET_CAR_ID, BOARD_SIZE, EXIT_ROW), false);
});
