import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useMapConsent } from '../mapConsent';
import { loadNaverMaps, onRefused } from '../naverMap';
import type { NaverMap, NaverMaps } from '../naverMap';

export type OpenMap = { map: NaverMap; maps: NaverMaps };
export type Spot = { latitude: number; longitude: number };
type Props = {
  className?: string;
  /** 처음 보여줄 곳 */
  center: Spot;
  zoom: number;
  /** 둘 이상이면 모두 보이게 맞춘다 */
  fit?: Spot[];
  /** 글 사이에 있는 작은 지도. 휠을 굴리면 지도가 아니라 화면이 움직인다 */
  small?: boolean;
  /** 지도 없이 볼 때 함께 보여줄 것 */
  without?: ReactNode;
  /** 지도 위에 올릴 것 */
  children: (open: OpenMap) => ReactNode;
};

// 지도 자리. 동의하기 전에는 네이버 지도를 불러오지 않는다
export default function MapBox(props: Props) {
  const { choice, choose, cancel } = useMapConsent();
  const [failed, setFailed] = useState(false);

  if (choice === 'yes' && !failed) {
    return (
      <>
        <Opened {...props} onFail={() => setFailed(true)} />
        <Cancel cancel={cancel} />
      </>
    );
  }
  const ask = (
    <div className={`mp mpw ${props.className ?? ''}`}>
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
  return choice === 'yes' ? (
    <>
      {ask}
      <Cancel cancel={cancel} />
    </>
  ) : (
    ask
  );
}

function Cancel({ cancel }: { cancel: () => Promise<void> }) {
  const [failed, setFailed] = useState(false);
  return (
    <div className="mp-x">
      <button
        onClick={() => {
          setFailed(false);
          cancel().catch(() => setFailed(true));
        }}
      >
        지도 동의 취소
      </button>
      {failed && <span role="alert">취소하지 못했어요. 잠시 뒤에 다시 눌러 주세요.</span>}
    </div>
  );
}

function Opened({ className, center, zoom, fit, small, children, onFail }: Props & { onFail: () => void }) {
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
          scrollWheel: !small,
        });
        if (fit && fit.length > 1) {
          const lats = fit.map((s) => s.latitude);
          const lngs = fit.map((s) => s.longitude);
          map.fitBounds(
            new maps.LatLngBounds(
              new maps.LatLng(Math.min(...lats), Math.min(...lngs)),
              new maps.LatLng(Math.max(...lats), Math.max(...lngs)),
            ),
            { top: 30, right: 30, bottom: 30, left: 30, maxZoom: 15 },
          );
        }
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
    <div className={`mp ${className ?? ''}`}>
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
