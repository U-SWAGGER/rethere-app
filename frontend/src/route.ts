import { metersBetween } from '@/shared/lib';
import type { Spot } from '@/shared/lib';

// 옛 화면이 쓰는 자리. 새 코드는 '@/entities/trip'과 '@/shared/lib'에서 바로 가져온다
export { canShare, hasSpot, namesToShare } from '@/entities/trip';
export type { Spot };

/** 두 곳의 직선거리(km) */
export const distanceKm = (a: Spot, b: Spot) => metersBetween(a, b) / 1000;
