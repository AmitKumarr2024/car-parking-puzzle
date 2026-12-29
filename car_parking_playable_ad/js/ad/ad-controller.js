import { exitToStore } from "./exit-handler.js";

export class AdController {
  constructor(ui) {
    this.ui = ui;
  }

  install() {
    const result = exitToStore();
    if (result.status === "destination-missing") {
      this.ui.setAdStatus("Install destination not configured. Add the official Play Store listing before release.");
    } else if (result.status === "exit-requested") {
      this.ui.setAdStatus("");
    }
  }
}
