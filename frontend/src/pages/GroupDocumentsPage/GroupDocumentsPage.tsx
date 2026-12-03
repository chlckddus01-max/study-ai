import { useParams } from 'react-router'
import ComingSoon from '../../components/ComingSoon/ComingSoon'
import { mockGroups } from '../../mocks/mainData'

// SCR-001 문서 업로드 (/groups/:groupId/documents) — 구현 전 "준비 중"
function GroupDocumentsPage() {
  // useParams: URL의 :groupId 부분 값을 꺼낸다. URL 값은 항상 문자열이라 숫자로 바꿔서 비교
  const { groupId } = useParams()
  const group = mockGroups.find((g) => g.id === Number(groupId))

  return (
    <ComingSoon
      title={group ? `${group.name} · 문서` : '그룹 문서'}
      description="문서 업로드와 문서 목록 화면은 다음 단계에서 만들어요."
    />
  )
}

export default GroupDocumentsPage
