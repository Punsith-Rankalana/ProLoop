package com.jobplatform.skills;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillRegistryTest {

    @Test
    void jsAndJavaScriptShareOneId() {
        assertEquals("javascript", SkillRegistry.idFor("JS"));
        assertEquals(SkillRegistry.idFor("JavaScript"), SkillRegistry.idFor("js"));
        assertEquals(SkillRegistry.idFor("ECMAScript"), SkillRegistry.idFor("Javascript"));
    }

    @Test
    void javaJavaScriptCSharpAndSpringBootAreAllDifferent() {
        List<String> ids = SkillRegistry.idsOf(List.of("Java", "JavaScript", "C#", "Spring Boot"));
        assertEquals(4, ids.size());
        assertEquals(List.of("java", "javascript", "c#", "springboot"), ids);
    }

    @Test
    void spellingVariantsOfOneSkillCollapse() {
        assertEquals(SkillRegistry.idFor("Spring Boot"), SkillRegistry.idFor("spring-boot"));
        assertEquals(SkillRegistry.idFor("React.js"), SkillRegistry.idFor("react"));
        assertEquals(SkillRegistry.idFor("C#"), SkillRegistry.idFor("csharp"));
        assertEquals(List.of("javascript"), SkillRegistry.idsOf(List.of("JS", "javascript", " JavaScript ", "")));
    }

    @Test
    void typosOfKnownSkillsAreRepairedButShortNamesAreNot() {
        assertEquals("python", SkillRegistry.idFor("pyhton"));
        assertEquals("selenium", SkillRegistry.idFor("Selenuim"));
        assertNotEquals("java", SkillRegistry.idFor("jav"));
    }

    @Test
    void unknownSkillsStillGetAStableId() {
        assertEquals("zigcompiler", SkillRegistry.idFor("Zig Compiler"));
        assertEquals("", SkillRegistry.idFor("   "));
    }

    @Test
    void mentionedInUsesAliasesAndWholeWords() {
        assertTrue(SkillRegistry.mentionedIn("We use JS and Postman daily", "JavaScript"));
        assertTrue(SkillRegistry.mentionedIn("Experience with Spring Boot", "Spring Boot"));
        assertFalse(SkillRegistry.mentionedIn("We write Javascript apps", "Java"));
        assertFalse(SkillRegistry.mentionedIn("nothing relevant here", "Selenium"));
    }

    @Test
    void roleAliasesAreSeparateFromSkillAliases() {
        assertEquals(List.of("qa-testing"), RoleRegistry.familiesFor("QA Tester"));
        assertEquals(List.of("qa-testing"), RoleRegistry.familiesFor("Software Tester (Remote)"));
        assertEquals(List.of("qa-testing"), RoleRegistry.familiesFor("Junior API Tester"));
        // a skill name is not a role
        assertTrue(RoleRegistry.familiesFor("Selenium").isEmpty());
        assertNotEquals(SkillRegistry.idFor("QA Tester"), SkillRegistry.idFor("Software Tester"));
    }
}
