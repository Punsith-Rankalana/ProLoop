package com.jobplatform.chat;

import java.util.Map;

/** Practical next steps for a skill the vacancy asks for and the profile does not show. Templates, no AI. */
public final class SkillAdvice {

    /** Skill id -> a small first task that proves the skill. */
    private static final Map<String, String> STARTERS = Map.ofEntries(
            Map.entry("selenium", "start with a login test covering valid and invalid credentials"),
            Map.entry("postman", "build a Postman collection for a public API with tests for status codes and response bodies"),
            Map.entry("apitesting", "write test cases for a public REST API covering success, validation errors and missing authentication"),
            Map.entry("testcases", "write test cases for a login page, each with steps, expected result and priority"),
            Map.entry("bugreporting", "write three bug reports for an open-source app, each with steps to reproduce, expected and actual result"),
            Map.entry("manualtesting", "run a test pass on a small app and record what you checked and what failed"),
            Map.entry("testautomation", "automate one repeatable check, such as a login flow, and keep the script in a repository"),
            Map.entry("regressiontesting", "keep a checklist of checks you re-run after every change to a small app"),
            Map.entry("cypress", "write end-to-end tests for the sign-up and login pages of a small web app"),
            Map.entry("playwright", "write end-to-end tests for a login flow and run them in two browsers"),
            Map.entry("junit", "add unit tests with edge cases to a small Java project"),
            Map.entry("testng", "add a small TestNG suite with grouped tests to a Java project"),
            Map.entry("jira", "set up a free Jira project, log a few tickets and move them through a workflow"),
            Map.entry("sql", "practise joins and filters on a sample database and keep the queries in a repository"),
            Map.entry("git", "put a small project on GitHub with several meaningful commits and one pull request"),
            Map.entry("java", "build a small command-line application and publish it with a short README"),
            Map.entry("springboot", "build a REST API with two endpoints and tests, then publish it"),
            Map.entry("python", "write a small script that reads a file and reports a summary, and publish it"),
            Map.entry("javascript", "build a small interactive page and publish it"),
            Map.entry("react", "build a small app with a form and a list, and publish it"),
            Map.entry("docker", "containerise a small app with a Dockerfile and document how to run it"),
            Map.entry("agile", "describe a project you ran in sprints, with what was planned and delivered"));

    private SkillAdvice() {
    }

    public static String advice(String skillId, String label, boolean required) {
        String lead = required ? "This role requires " + label + "." : "This role prefers " + label + ".";
        String starter = STARTERS.get(skillId);
        String learning = starter != null
                ? "start small: " + starter + "."
                : "build a small project that uses " + label + " and add it to your profile.";
        return lead + " If you've used it, add a project or work-history line that shows what you did with it."
                + " If you're learning it, " + learning;
    }
}
