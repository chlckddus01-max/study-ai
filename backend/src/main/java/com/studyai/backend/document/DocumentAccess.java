package com.studyai.backend.document;

import com.studyai.backend.common.NotFoundException;
import com.studyai.backend.group.GroupAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 문서 권한 검사: "이 문서가 속한 그룹의 멤버인가".
 * 문서 API(상세, 원본, 채팅, 요약, 다시 시도)는 처리 전에 모두 이것을 부른다. 문서가 없으면 404, 멤버가 아니면 403
 */
@Component
@RequiredArgsConstructor
public class DocumentAccess {

    private final DocumentRepository documentRepository;
    private final GroupAccess groupAccess;

    public Document requireMember(Long documentId, Long userId) {
        Document doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("문서를 찾을 수 없어요: " + documentId));
        groupAccess.requireMember(doc.getGroupId(), userId);
        return doc;
    }
}
