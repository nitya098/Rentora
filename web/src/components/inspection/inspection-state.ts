import type { InspectionDetail, InspectionItem, Photo } from "@/lib/inspection/types";

/** Pure helpers that update the cached inspection after a mutation, keeping the counts in step. */

export function replaceItem(detail: InspectionDetail, item: InspectionItem): InspectionDetail {
  return recount({
    ...detail,
    rooms: detail.rooms.map((room) => ({
      ...room,
      items: room.items.map((i) => (i.id === item.id ? item : i)),
    })),
  });
}

export function addPhoto(detail: InspectionDetail, itemId: string, photo: Photo): InspectionDetail {
  return recount({
    ...detail,
    rooms: detail.rooms.map((room) => ({
      ...room,
      items: room.items.map((i) => (i.id === itemId ? { ...i, photos: [...i.photos, photo] } : i)),
    })),
  });
}

export function removePhoto(detail: InspectionDetail, itemId: string, photoId: string): InspectionDetail {
  return recount({
    ...detail,
    rooms: detail.rooms.map((room) => ({
      ...room,
      items: room.items.map((i) => (i.id === itemId ? { ...i, photos: i.photos.filter((p) => p.id !== photoId) } : i)),
    })),
  });
}

function recount(detail: InspectionDetail): InspectionDetail {
  let checked = 0;
  let total = 0;
  let photos = 0;
  const rooms = detail.rooms.map((room) => {
    const roomChecked = room.items.filter((i) => i.condition !== "NOT_CHECKED").length;
    checked += roomChecked;
    total += room.items.length;
    photos += room.items.reduce((sum, i) => sum + i.photos.length, 0);
    return { ...room, checkedItems: roomChecked };
  });
  return { ...detail, rooms, summary: { ...detail.summary, checkedItems: checked, totalItems: total, photoCount: photos } };
}
