package com.studyai.backend.group;

import com.studyai.backend.auth.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
