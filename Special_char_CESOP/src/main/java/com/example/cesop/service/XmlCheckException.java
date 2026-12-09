package com.example.cesop.service;

import java.util.List;

public class XmlCheckException extends RuntimeException {
    private final List<String> problems;

    public XmlCheckException(String message, List<String> problems) {
        super(message);
        this.problems = problems;
    }

    public List<String> getProblems() { return problems; }
}
