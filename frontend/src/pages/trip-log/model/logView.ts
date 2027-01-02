/** 아직 리뷰를 쓰지 않은 곳의 안내. 이름은 세 곳까지만 적는다 */
export const waitingText = (names: string[]) =>
  `${names.slice(0, 3).join(', ')}${names.length > 3 ? ` 외 ${names.length - 3}곳` : ''}의 리뷰가 아직 없어요`;

/** 다녀온 곳의 수. 한 곳에 리뷰를 여러 번 써도 한 곳이다 */
export const placeCount = (reviews: { placeId: number }[]) => new Set(reviews.map((r) => r.placeId)).size;
