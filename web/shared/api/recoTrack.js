import { http, newIdempotencyKey } from "./client.js";

function send(payload) {
  http.post("/reco/event", payload, { silent401: true }).catch(() => {});
}

export function trackImpressions(items, scene) {
  if (!items || !items.length) return;
  const batchId = newIdempotencyKey();
  items.forEach((item, position) => {
    if (!item || !item.id) return;
    send({
      batchId,
      activityId: item.id,
      eventType: "EXPOSE",
      position,
      scene
    });
  });
}

export function trackClick(item, position, scene) {
  if (!item || !item.id) return;
  send({
    batchId: newIdempotencyKey(),
    activityId: item.id,
    eventType: "CLICK",
    position: position || 0,
    scene
  });
}
