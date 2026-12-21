/**
 * Shrinks a phone photo before upload: at most 2048 px on the long side, JPEG at 85% quality.
 * A 4 MB camera photo typically becomes ~400 KB, which matters on mobile data. Rotation from EXIF is
 * applied first, so the stored image looks the same as on the phone. iPhone HEIC photos decode in Safari
 * and come out as JPEG.
 *
 * If the browser can't decode the file, the original is uploaded unchanged and the server decides.
 */
export async function compressPhoto(file: File, maxSide = 2048, quality = 0.85): Promise<Blob> {
  if (typeof createImageBitmap !== "function") return file;
  try {
    const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
    const scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height));
    const width = Math.round(bitmap.width * scale);
    const height = Math.round(bitmap.height * scale);
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    if (!context) return file;
    context.drawImage(bitmap, 0, 0, width, height);
    bitmap.close();
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", quality));
    // Keep the original if re-encoding didn't help (already small, or a screenshot PNG).
    return blob && blob.size < file.size ? blob : file;
  } catch {
    return file;
  }
}
