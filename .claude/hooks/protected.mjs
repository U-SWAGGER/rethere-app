// Claude가 고치면 안 되는 파일의 목록. protect-files.mjs가 쓴다

/** 막을 까닭. 고쳐도 되면 undefined. path는 저장소 맨 위에서 본 경로, merged는 develop에 이미 있는지다 */
export function reason(path, merged) {
  if (path.startsWith('contracts/') && path !== 'contracts/README.md') {
    return '데이터 저장소에서 받은 파일이다. 틀린 값은 데이터 저장소에서 고쳐 다시 받는다 (contracts/README.md).';
  }
  if (!/^backend\/src\/main\/resources\/db\/migration\/[^/]+\.sql$/.test(path)) return undefined;
  if (/__seed(_changes)?\.sql$/.test(path)) {
    return '데이터 저장소에서 받은 SQL이다. 내용을 바꾸면 해시가 달라진다 (contracts/README.md).';
  }
  if (merged()) return '이미 합친 V 파일이다. 고치면 서버가 켜지지 않는다. 새 V 파일을 더한다 (docs/16 5장).';
  return undefined;
}
