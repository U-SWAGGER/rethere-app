export type Menu = 'works' | 'map' | 'saved' | 'trips' | 'records' | 'admin';
export type Tab = 'home' | 'map' | 'trips' | 'me';

const MENUS: [RegExp, Menu][] = [
  [/^\/(works|places)(\/|$)/, 'works'],
  [/^\/map$/, 'map'],
  [/^\/records\/saved$/, 'saved'],
  [/^\/(records\/)?trips(\/|$)/, 'trips'],
  [/^\/(records$|logs\/|reviews\/)/, 'records'],
  [/^\/admin(\/|$)/, 'admin'],
];

const TABS: [RegExp, Tab][] = [
  [/^\/($|works(\/|$)|search$)/, 'home'],
  [/^\/map$/, 'map'],
  [/^\/records\/trips$/, 'trips'],
  [/^\/(me|records|records\/saved)$/, 'me'],
];

const find = <T>(rules: [RegExp, T][], pathname: string) =>
  rules.find(([rule]) => rule.test(pathname.replace(/(.)\/$/, '$1')))?.[1];

/** 머리말에서 표시할 메뉴 */
export const menuOf = (pathname: string) => find(MENUS, pathname);

/** 하단 탭에서 표시할 탭. 없으면 그 화면에는 하단 탭이 나오지 않는다. 장소, 여행 일정, 쓰는 화면에는 데모에도 없다 */
export const tabOf = (pathname: string) => find(TABS, pathname);
