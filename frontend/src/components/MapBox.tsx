import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useMapConsent } from '../mapConsent';
import { loadNaverMaps, onRefused } from '../naverMap';
import type { NaverMap, NaverMaps } from '../naverMap';

export type OpenMap = { map: NaverMap; maps: NaverMaps };
type Props = {
  /** 처음 보여줄 곳 */
  center: { latitude: number; longitude: number };
  zoom: number;
  /** 지도 없이 볼 때 함께 보여줄 것 */
  without?: ReactNode;
  /** 지도 위에 올릴 것 */
  children: (open: OpenMap) => ReactNode;
};

// 지도 자리. 동의하기 전에는 네이버 지도를 불러오지 않는다
export default function MapBox(props: Props) {
  const { choice, choose } = useMapConsent();
  const [failed, setFailed] = useState(false);

  if (choice === 'yes' && !failed) return <Opened {...props} onFail={() => setFailed(true)} />;
  return (
    <div className="mp mpw">
      {choice === 'yes' ? (
        <div className="mpg" role="alert">
          <strong>지도를 불러오지 못했어요</strong>
          <p>인터넷 연결을 확인하고 다시 시도해 주세요. 장소 정보는 그대로 볼 수 있어요.</p>
          <div>
            <button className="btn sec2" onClick={() => setFailed(false)}>
              다시 불러오기
            </button>
            {props.without}
          </div>
        </div>
      ) : choice === 'no' ? (
        <div className="mpg">
          <strong>지도 없이 보고 있어요</strong>
          <p>지도를 열면 이용 정보가 네이버에 전달돼요.</p>
          <div>
            <button className="btn sec2" onClick={() => choose('yes')}>
              동의하고 지도 보기
            </button>
            {props.without}
          </div>
        </div>
      ) : (
        choice === null && (
          <div className="mpg">
            <strong>네이버 지도로 위치를 보여 드려요</strong>
            <p>
              지도를 열면 IP 주소, 브라우저 정보, 지도에서 본 위치 같은 이용 정보가 네이버에 전달돼요. 동의하지 않아도 장소
              정보는 모두 볼 수 있어요.
            </p>
            <div>
              <button className="btn pri" onClick={() => choose('yes')}>
                동의하고 지도 보기
              </button>
              <button className="btn sec2" onClick={() => choose('no')}>
                지도 없이 보기
              </button>
            </div>
          </div>
        )
      )}
    </div>
  );
}

function Opened({ center, zoom, children, onFail }: Props & { onFail: () => void }) {
  const box = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState<OpenMap>();

  useEffect(() => {
    let gone = false;
    let map: NaverMap | undefined;
    const fail = () => !gone && onFail();
    const stopRefused = onRefused(fail);
    const resize = new ResizeObserver(() => map?.autoResize());
    loadNaverMaps()
      .then((maps) => {
        if (gone) return;
        map = new maps.Map(box.current!, {
          center: new maps.LatLng(center.latitude, center.longitude),
          zoom,
          minZoom: 6,
          scaleControl: false,
        });
        resize.observe(box.current!);
        setOpen({ map, maps });
      })
      .catch(fail);
    return () => {
      gone = true;
      stopRefused();
      resize.disconnect();
      try {
        map?.destroy();
      } catch {
        // 인증이 거절된 지도는 치우다가 오류를 낼 수 있다
      }
    };
    // 지도는 한 번만 만든다
  }, []);

  return (
    <div className="mp">
      <div ref={box} className="mp-in" role="application" aria-label="촬영지 지도" />
      {open ? (
        <>
          {children(open)}
          <div className="zm">
            <button onClick={() => open.map.setZoom(open.map.getZoom() + 1, true)} aria-label="지도 크게">
              +
            </button>
            <button onClick={() => open.map.setZoom(open.map.getZoom() - 1, true)} aria-label="지도 작게">
              −
            </button>
          </div>
        </>
      ) : (
        <p className="mp-say" role="status">
          지도를 불러오고 있어요.
        </p>
      )}
    </div>
  );
}
