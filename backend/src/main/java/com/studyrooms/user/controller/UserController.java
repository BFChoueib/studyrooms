package com.studyrooms.user.controller;

import com.studyrooms.user.dto.UserSummary;
import com.studyrooms.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    public List<UserSummary> search(@RequestParam(defaultValue = "") String q,
                                    Authentication authentication) {
        return userService.search(q, authentication.getName());
    }
}
