import type { Spot } from '@/shared/lib';

/**
 * 지금 있는 곳을 한 번만 묻는다. 단추를 눌렀을 때만 부른다.
 * 받은 위치는 화면에서만 쓴다. 서버로 보내거나 주소, 저장소, 로그에 남기지 않는다.
 * 실패하면 화면에 보여줄 말을 예외로 던진다
 */
export function askHere(): Promise<Spot> {
  return new Promise((resolve, reject) => {
    // https가 아니면 브라우저가 묻지도 않고 거절한다
    if (!window.isSecureContext || !navigator.geolocation) {
      return reject(new Error('이 브라우저에서는 지금 있는 곳을 알 수 없어요.'));
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve({ latitude: coords.latitude, longitude: coords.longitude }),
      (e) =>
        reject(
          new Error(
            e.code === e.PERMISSION_DENIED
              ? '위치를 허용하지 않아 내 주변을 찾지 못했어요. 지도와 목록은 그대로 볼 수 있어요.'
              : '지금 있는 곳을 찾지 못했어요. 잠시 뒤에 다시 눌러 주세요.',
          ),
        ),
      { enableHighAccuracy: true, timeout: 10_000, maximumAge: 60_000 },
    );
  });
}
