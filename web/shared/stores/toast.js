import { defineStore } from "pinia";

let seq = 0;

export const useToastStore = defineStore("toast", {
  state: () => ({ items: [] }),
  actions: {
    push(text, type = "info", duration = 3200) {
      const id = ++seq;
      this.items.push({ id, text, type });
      window.setTimeout(() => this.remove(id), duration);
      return id;
    },
    success(text) {
      return this.push(text, "success");
    },
    error(text) {
      return this.push(text, "error", 4200);
    },
    remove(id) {
      this.items = this.items.filter((item) => item.id !== id);
    }
  }
});
