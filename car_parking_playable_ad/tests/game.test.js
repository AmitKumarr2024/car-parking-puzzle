import test from "node:test";
import assert from "node:assert/strict";
import { createLevel, BOARD_SIZE, TARGET_CAR_ID, EXIT_ROW } from "../js/canvas/level.js";
import { isLegalBoard, moveCarTo, puzzleComplete } from "../js/canvas/collision.js";
import { Car } from "../js/canvas/car.js";
import { BoardGeometry } from "../js/canvas/geometry.js";
import { InputHandler } from "../js/canvas/input-handler.js";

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

for (const viewport of [{ width: 320, height: 480 }, { width: 480, height: 320 }, { width: 400, height: 760 }]) {
  test(`screen-coordinate touch drags solve the level at ${viewport.width}x${viewport.height}`, () => {
    const rect = { left: 31, top: 47, ...viewport };
    const geometry = new BoardGeometry(viewport.width, viewport.height, BOARD_SIZE);
    const handlers = new Map();
    const canvas = {
      addEventListener: (name, callback) => handlers.set(name, callback),
      getBoundingClientRect: () => rect,
      setPointerCapture: () => {},
      hasPointerCapture: () => false,
      releasePointerCapture: () => {}
    };
    let cars = createLevel();
    let committedMoves = 0;
    const input = new InputHandler(
      canvas,
      () => geometry,
      () => cars,
      (nextCars) => { cars = nextCars; },
      () => {},
      () => { committedMoves += 1; },
      BOARD_SIZE
    );
    input.enabled = true;

    const drag = (id, cells) => {
      const car = cars.find((item) => item.id === id);
      const before = cars.map(({ id: carId, row, column }) => ({ id: carId, row, column }));
      const horizontal = car.isHorizontal;
      const center = geometry.cellCenter(
        car.column + (horizontal ? (car.length - 1) / 2 : 0),
        car.row + (horizontal ? 0 : (car.length - 1) / 2)
      );
      const startX = rect.left + center.x;
      const startY = rect.top + center.y;
      const delta = cells * geometry.cellSize;
      const endX = startX + (horizontal ? delta : 0);
      const endY = startY + (horizontal ? 0 : delta);
      const event = (clientX, clientY) => ({
        clientX, clientY, pointerType: "touch", pointerId: 1, button: 0, preventDefault() {}
      });
      handlers.get("pointerdown")(event(startX, startY));
      handlers.get("pointermove")(event(endX, endY));
      handlers.get("pointerup")(event(endX, endY));
      assert.equal(isLegalBoard(cars, BOARD_SIZE), true);
      const movedCar = cars.find((item) => item.id === id);
      assert.equal(movedCar.isHorizontal, horizontal);
      assert.equal(horizontal ? movedCar.row : movedCar.column, horizontal ? car.row : car.column);
      assert.deepEqual(
        cars.filter((item) => item.id !== id).map(({ id: carId, row, column }) => ({ id: carId, row, column })),
        before.filter((item) => item.id !== id)
      );
      const vehicleCenter = geometry.vehicleCenter(movedCar);
      assert.equal(vehicleCenter.x, geometry.left + (movedCar.column + (horizontal ? movedCar.length / 2 : 0.5)) * geometry.cellSize);
      assert.equal(vehicleCenter.y, geometry.top + (movedCar.row + (horizontal ? 0.5 : movedCar.length / 2)) * geometry.cellSize);
    };

    drag("pink", -1);
    drag("pink", 1);
    drag("pink", -1);
    drag("blue", 2);
    drag(TARGET_CAR_ID, 4);
    assert.equal(committedMoves, 5);
    assert.equal(puzzleComplete(cars, TARGET_CAR_ID, BOARD_SIZE, EXIT_ROW), true);
  });
}

for (const viewport of [{ width: 390, height: 844 }, { width: 844, height: 390 }]) {
  test(`screen-coordinate drags preserve both lanes on an 8x8 board at ${viewport.width}x${viewport.height}`, () => {
    const boardSize = 8;
    const rect = { left: 19, top: 29, ...viewport };
    const geometry = new BoardGeometry(viewport.width, viewport.height, boardSize);
    const handlers = new Map();
    const canvas = {
      addEventListener: (name, callback) => handlers.set(name, callback),
      getBoundingClientRect: () => rect,
      setPointerCapture: () => {},
      hasPointerCapture: () => false,
      releasePointerCapture: () => {}
    };
    let cars = [
      new Car({ id: "horizontal", row: 2, column: 1, length: 2, orientation: "horizontal", color: "red" }),
      new Car({ id: "vertical", row: 4, column: 5, length: 3, orientation: "vertical", color: "blue" })
    ];
    const input = new InputHandler(canvas, () => geometry, () => cars, (nextCars) => { cars = nextCars; }, () => {}, () => {}, boardSize);
    input.enabled = true;

    const drag = (id, cells) => {
      const before = cars.map(({ id: carId, row, column }) => ({ id: carId, row, column }));
      const car = cars.find((item) => item.id === id);
      const center = geometry.vehicleCenter(car);
      const startX = rect.left + center.x;
      const startY = rect.top + center.y;
      const delta = cells * geometry.cellSize;
      const event = (clientX, clientY) => ({
        clientX, clientY, pointerType: "touch", pointerId: 2, button: 0, preventDefault() {}
      });
      handlers.get("pointerdown")(event(startX, startY));
      handlers.get("pointermove")(event(startX + (car.isHorizontal ? delta : 0), startY + (car.isHorizontal ? 0 : delta)));
      handlers.get("pointerup")(event(startX + (car.isHorizontal ? delta : 0), startY + (car.isHorizontal ? 0 : delta)));

      assert.equal(isLegalBoard(cars, boardSize), true);
      const movedCar = cars.find((item) => item.id === id);
      assert.equal(car.isHorizontal ? movedCar.row : movedCar.column, car.isHorizontal ? car.row : car.column);
      assert.deepEqual(
        cars.filter((item) => item.id !== id).map(({ id: carId, row, column }) => ({ id: carId, row, column })),
        before.filter((item) => item.id !== id)
      );
      assert.ok(geometry.vehicleCenter(movedCar).x >= geometry.left);
      assert.ok(geometry.vehicleCenter(movedCar).x <= geometry.left + geometry.size);
      assert.ok(geometry.vehicleCenter(movedCar).y >= geometry.top);
      assert.ok(geometry.vehicleCenter(movedCar).y <= geometry.top + geometry.size);
    };

    drag("horizontal", 3);
    drag("horizontal", -2);
    drag("vertical", -2);
    drag("vertical", 1);
    assert.equal(cars.find((car) => car.id === "horizontal").column, 2);
    assert.equal(cars.find((car) => car.id === "vertical").row, 3);
  });
}
