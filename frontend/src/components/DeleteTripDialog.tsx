import ConfirmDialog from './ConfirmDialog';

// 여행을 지우기 전에 묻는 창
export default function DeleteTripDialog({ onDelete, onClose }: { onDelete: () => void; onClose: () => void }) {
  return (
    <ConfirmDialog
      title="여행을 지울까요?"
      text="일행 모두에게서 정산과 메모가 사라져요. 30일 안에는 되살릴 수 있어요."
      action="지우기"
      onConfirm={onDelete}
      onClose={onClose}
    />
  );
}
