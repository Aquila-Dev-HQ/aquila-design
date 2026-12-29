package com.example.designapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A site that adds the module and nothing else. It lives outside {@code dev.aquilacms}, so the module has to register
 * itself through auto-configuration, as in a real site.
 */
@SpringBootApplication
public class DesignApp {}
