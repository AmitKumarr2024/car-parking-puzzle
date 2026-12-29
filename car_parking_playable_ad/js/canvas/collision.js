export function vehicleCells(car) {
  const cells = [];
  for (let offset = 0; offset < car.length; offset += 1) {
    cells.push(car.isHorizontal
      ? { row: car.row, column: car.column + offset }
      : { row: car.row + offset, column: car.column });
  }
  return cells;
}

export function isInBounds(car, boardSize) {
  return car.row >= 0
    && car.column >= 0
    && (car.isHorizontal
      ? car.row < boardSize && car.column + car.length <= boardSize
      : car.column < boardSize && car.row + car.length <= boardSize);
}

export function carsOverlap(first, second) {
  if (first.id === second.id) return false;
  const firstCells = vehicleCells(first);
  const occupied = new Set(firstCells.map((cell) => `${cell.row}:${cell.column}`));
  return vehicleCells(second).some((cell) => occupied.has(`${cell.row}:${cell.column}`));
}

export function isLegalBoard(cars, boardSize) {
  if (new Set(cars.map((car) => car.id)).size !== cars.length) return false;
  return cars.every((car, index) => isInBounds(car, boardSize)
    && cars.slice(index + 1).every((other) => !carsOverlap(car, other)));
}

export function canPlaceCar(cars, candidate, boardSize) {
  return isInBounds(candidate, boardSize)
    && cars.every((other) => other.id === candidate.id || !carsOverlap(candidate, other));
}

export function legalRange(cars, carId, boardSize) {
  const car = cars.find((item) => item.id === carId);
  if (!car) throw new Error(`Unknown vehicle: ${carId}`);
  const axis = car.isHorizontal ? "column" : "row";
  let minimum = car[axis];
  let maximum = car[axis];

  for (const step of [-1, 1]) {
    let position = car[axis];
    while (true) {
      position += step;
      const candidate = { ...car, [axis]: position };
      if (!canPlaceCar(cars, candidate, boardSize)) break;
      if (step < 0) minimum = position;
      else maximum = position;
    }
  }

  return { axis, minimum, maximum };
}

export function moveCarTo(cars, carId, requestedPosition, boardSize) {
  const car = cars.find((item) => item.id === carId);
  if (!car) throw new Error(`Unknown vehicle: ${carId}`);
  const { axis, minimum, maximum } = legalRange(cars, carId, boardSize);
  const position = Math.max(minimum, Math.min(maximum, Math.round(requestedPosition)));
  const moved = position !== car[axis];
  const nextCars = moved
    ? cars.map((item) => item.id === carId ? { ...item, [axis]: position } : item)
    : cars;

  return { cars: nextCars, moved, position };
}

export function puzzleComplete(cars, targetId, boardSize, exitRow) {
  const target = cars.find((car) => car.id === targetId);
  return Boolean(target
    && target.isHorizontal
    && target.row === exitRow
    && target.column + target.length === boardSize);
}
