import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { apiQuery, pageQuery, readPlaceFilter } from '@/entities/place';
import type { PlaceFilter } from '@/entities/place';
import { fitSpots } from '@/features/show-map';
import type { OpenMap } from '@/features/show-map';
import { api } from '@/shared/api';
import type { MapPin, PlaceList } from '@/shared/api';
import { nearMe } from '@/shared/lib';
import type { Spot } from '@/shared/lib';
import { askHere } from './askHere';
import { hasPin } from './mapList';
import type { Row } from './mapList';

// 전국이 다 보이는 곳
export const KOREA = { latitude: 36.2, longitude: 127.9 };
export const KOREA_ZOOM = 7;

/** 지도와 장소 목록의 상태. 목록과 핀은 같은 답을 쓴다. 조건은 주소에만 둔다 */
export function useMapView() {
  const [params, setParams] = useSearchParams();
  const filter = readPlaceFilter(params);
  const query = apiQuery(filter);
  const [found, setFound] = useState<{ query: string; list: PlaceList }>();
  const [failed, setFailed] = useState(false);
  const [tries, setTries] = useState(0);
  const [selected, setSelected] = useState<number>();
  // 모바일에서만 쓴다. PC에서는 둘 다 보인다
  const [view, setView] = useState<'list' | 'map'>('list');
  // 지도를 열었을 때만 있다. 없으면 목록에서 누른 장소로 바로 간다
  const [open, setOpen] = useState<OpenMap>();
  // 내 주변을 볼 때만 있다. 이 화면을 나가면 사라진다. 주소나 저장소에 적지 않는다
  const [here, setHere] = useState<Spot>();
  const [asking, setAsking] = useState(false);
  const [askFailed, setAskFailed] = useState('');

  useEffect(() => {
    let old = false;
    setFailed(false);
    api<PlaceList>(`/api/places?${query}`)
      // 조건을 빨리 바꾸면 앞의 답이 늦게 올 수 있다
      .then((list) => !old && setFound({ query, list }))
      .catch(() => !old && setFailed(true));
    return () => {
      old = true;
    };
  }, [query, tries]);

  const change = (part: Partial<PlaceFilter>, replace = false) => {
    setSelected(undefined);
    setParams(pageQuery({ ...filter, ...part }), { replace, preventScrollReset: true });
  };

  const list = found?.list;
  const items: Row[] = !list ? [] : here ? nearMe(list.items, here) : list.items;
  const pins = items.filter(hasPin);

  const toggleNear = () => {
    setSelected(undefined);
    setAskFailed('');
    if (here) return setHere(undefined);
    setAsking(true);
    askHere()
      .then(setHere, (e: Error) => setAskFailed(e.message))
      .finally(() => setAsking(false));
  };

  // 조건이 바뀌면 거른 곳이 다 보이게 옮긴다
  useEffect(() => {
    if (!open || !found) return;
    if (here) fitSpots(open, [here, ...pins], 15);
    else if (found.query && pins.length > 0) fitSpots(open, pins, 14);
    else open.map.morph(new open.maps.LatLng(KOREA.latitude, KOREA.longitude), KOREA_ZOOM);
  }, [open, found?.query, here]);

  /** 목록에서 누른 곳을 지도에서 보여준다. 지도를 열었을 때만 부른다 */
  const show = (p: MapPin) => {
    setSelected(p.placeId);
    setView('map');
    open!.map.morph(new open!.maps.LatLng(p.latitude, p.longitude), Math.max(open!.map.getZoom(), 14));
  };

  return {
    filter,
    /** 걸린 조건이 있는지 */
    picked: query !== '',
    change,
    clear: () => change({ q: '', region: '', state: '', work: '' }),
    /** 아직 불러오지 않았으면 undefined */
    list,
    items,
    pins,
    failed,
    retry: () => setTries((n) => n + 1),
    chosen: pins.find((p) => p.placeId === selected),
    select: setSelected,
    view,
    setView,
    open,
    setOpen,
    show,
    here,
    asking,
    askFailed,
    toggleNear,
  };
}
