package com.levviata.integratedntwiki.wiki;

/** A loaded wiki article: its canonical title and rendered HTML. */
public record Article(String title, String html) {}
