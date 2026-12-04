package ru.kazan.citythanks.moderation.domain;

public interface Check {

    String code();

    CheckResult run(CheckContext context);
}
