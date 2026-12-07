package com.studyrooms.user.service;

import com.studyrooms.common.exception.NotFoundException;
import com.studyrooms.user.dto.UserSummary;
import com.studyrooms.user.entity.User;
import com.studyrooms.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final int MAX_RESULTS = 10;

    private final UserRepository userRepository;

    /** Finds users to start a DM with. Requires at least 2 characters. */
    @Transactional(readOnly = true)
    public List<UserSummary> search(String query, String currentUsername) {
        if (query == null || query.trim().length() < 2) {
            return List.of();
        }

        User current = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return userRepository.searchByUsername(
                        query.trim(),
                        current.getId(),
                        PageRequest.of(0, MAX_RESULTS))
                .stream()
                .map(UserSummary::from)
                .toList();
    }
}
