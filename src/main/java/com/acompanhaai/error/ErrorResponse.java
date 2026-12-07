package com.acompanhaai.error;

import java.util.Map;

public record ErrorResponse(String message, Map<String, String> fields) {
}
