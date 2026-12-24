// 아직 만들지 않은 화면
export default function Preparing({ title }: { title: string }) {
  return (
    <section className="wrap" style={{ paddingTop: '48px' }}>
      <title>{`${title} | Re:There`}</title>
      <h1>{title}</h1>
      <p className="sub">아직 준비하고 있는 화면이에요.</p>
    </section>
  );
}
