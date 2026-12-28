export const PHOTO_MAX = 4;
const SIDE_MAX = 1600;

/** 긴 쪽이 max를 넘지 않게 줄인다. 작은 사진은 키우지 않는다 */
export function fit(width: number, height: number, max = SIDE_MAX): [number, number] {
  const scale = Math.min(1, max / Math.max(width, height));
  return [Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale))];
}

/** 보내기 전에 줄이고 바로 세운다. 서버가 받지 않는 WebP나 HEIC도 브라우저가 열 수 있으면 JPEG가 된다. 못 열면 오류다 */
export async function shrink(file: Blob): Promise<Blob> {
  const photo = await createImageBitmap(file);
  const canvas = document.createElement('canvas');
  [canvas.width, canvas.height] = fit(photo.width, photo.height);
  const g = canvas.getContext('2d')!;
  // JPEG에는 투명한 곳이 없어서 그대로 두면 검게 나온다
  g.fillStyle = '#fff';
  g.fillRect(0, 0, canvas.width, canvas.height);
  g.drawImage(photo, 0, 0, canvas.width, canvas.height);
  photo.close();
  return new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('사진을 바꾸지 못했다'))), 'image/jpeg', 0.85),
  );
}
