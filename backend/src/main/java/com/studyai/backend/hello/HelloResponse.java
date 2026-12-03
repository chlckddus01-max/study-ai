package com.studyai.backend.hello;

/** GET /api/hello 응답 바디. record는 Jackson이 {"message": "..."} 형태로 직렬화한다. */
public record HelloResponse(String message) {
}
