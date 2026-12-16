package com.studyai.backend.group;

import com.studyai.backend.auth.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    /** 그룹 만들기. 만든 사람은 OWNER. 응답에 초대 코드 포함 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroupResponses.GroupDetail create(@AuthenticationPrincipal AuthUser user,
                                             @Valid @RequestBody CreateGroupRequest request) {
        return groupService.create(user.id(), request.name(), request.description());
    }

    /** 내가 속한 그룹 목록 (멤버 수, 문서 수 포함) */
    @GetMapping("/me")
    public List<GroupResponses.GroupSummary> myGroups(@AuthenticationPrincipal AuthUser user) {
        return groupService.myGroups(user.id());
    }

    /** 그룹 상세 (이름, 초대 코드, 멤버 목록). 멤버가 아니면 403 */
    @GetMapping("/{groupId}")
    public GroupResponses.GroupDetail detail(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId) {
        return groupService.detail(groupId, user.id());
    }

    /** 초대 코드로 참여. 이미 멤버여도 성공. 없는 코드면 404 */
    @PostMapping("/join")
    public GroupResponses.GroupDetail join(@AuthenticationPrincipal AuthUser user,
                                           @Valid @RequestBody JoinGroupRequest request) {
        return groupService.join(user.id(), request.inviteCode());
    }

    /** 그룹 나가기. 방장은 먼저 방장을 넘겨야 한다(409). 데모 계정은 데모 그룹에서 못 나간다(403) */
    @DeleteMapping("/{groupId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId) {
        groupService.leave(groupId, user.id());
    }

    /** 방장 넘기기 (방장만). 대상은 이 그룹의 현재 멤버 */
    @PostMapping("/{groupId}/owner")
    public GroupResponses.GroupDetail transferOwner(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId,
                                                    @Valid @RequestBody TransferOwnerRequest request) {
        return groupService.transferOwner(groupId, user.id(), request.userId());
    }

    /**
     * 멤버 내보내기 (방장만, 자기 자신은 불가). 초대 코드도 새로 바뀌므로 바뀐 그룹 상세를 돌려준다.
     * "/members/me"(나가기)와 주소 모양이 같지만, Spring은 글자가 정해진 주소를 먼저 고른다
     */
    @DeleteMapping("/{groupId}/members/{userId}")
    public GroupResponses.GroupDetail removeMember(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId,
                                                   @PathVariable Long userId) {
        return groupService.removeMember(groupId, user.id(), userId);
    }

    /** 초대 코드 재발급 (방장만). 이전 코드는 바로 무효 */
    @PostMapping("/{groupId}/invite-code")
    public GroupResponses.GroupDetail reissueInviteCode(@AuthenticationPrincipal AuthUser user,
                                                        @PathVariable Long groupId) {
        return groupService.reissueInviteCode(groupId, user.id());
    }

    /**
     * 그룹 삭제 (방장만). body의 name이 그룹 이름과 같아야 지운다(400). 그 안의 문서·퀴즈·기록도 모두 지워진다.
     * DELETE에도 body를 실을 수 있다. 확인용 이름을 주소(?name=)에 넣으면 서버 접속 기록에 남아서 body로 받는다
     */
    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable Long groupId,
                       @Valid @RequestBody DeleteGroupRequest request) {
        groupService.delete(groupId, user.id(), request.name());
    }

    public record DeleteGroupRequest(@NotBlank(message = "확인을 위해 그룹 이름을 입력해 주세요") String name) {
    }

    public record TransferOwnerRequest(@NotNull(message = "새 방장을 골라 주세요") Long userId) {
    }

    public record CreateGroupRequest(
            @NotBlank(message = "그룹 이름을 입력해 주세요")
            @Size(max = 50, message = "그룹 이름은 50자 이하로 입력해 주세요")
            String name,

            @Size(max = 200, message = "설명은 200자 이하로 입력해 주세요")
            String description) {
    }

    public record JoinGroupRequest(
            @NotBlank(message = "초대 코드를 입력해 주세요")
            @Size(max = 20, message = "초대 코드가 너무 길어요")
            String inviteCode) {
    }
}
