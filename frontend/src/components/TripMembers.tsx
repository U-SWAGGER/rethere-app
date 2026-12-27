// 여행 화면의 "함께 가는 사람". 목록과 내보내기는 일행 관리(#30)에서 채운다. 만든 사람이 아니면 onInvite가 없다
export default function TripMembers({ onInvite }: { onInvite?: () => void }) {
  return (
    <section className="tpb" aria-labelledby="member-title">
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '12px' }}>
        <h2 className="h2" id="member-title">
          함께 가는 사람
        </h2>
        {onInvite && (
          // 단추가 높아서 옆 칸의 제목과 어긋나지 않게 한다
          <button type="button" className="btn sec2" style={{ margin: '-8px 0' }} onClick={onInvite}>
            일행 초대
          </button>
        )}
      </div>
      <p className="sub" style={{ marginTop: '10px' }}>
        일행 목록은 아직 준비하고 있어요.
      </p>
    </section>
  );
}
