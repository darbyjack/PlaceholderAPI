/*
 * This file is part of PlaceholderAPI
 *
 * PlaceholderAPI
 * Copyright (c) 2015 - 2026 PlaceholderAPI Team
 *
 * PlaceholderAPI free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package me.clip.placeholderapi.internal.command;

/** Result of a command application decision. Message formatting is left to the platform. */
public final class CommandOutcome {

    public enum Status { EXECUTED, UNKNOWN_COMMAND, DENIED, INVALID_ARGUMENTS }

    private final Status status;
    private final String command;
    private final String detail;

    private CommandOutcome(final Status status, final String command, final String detail) {
        this.status = status;
        this.command = command;
        this.detail = detail;
    }

    public static CommandOutcome executed(final String command) {
        return new CommandOutcome(Status.EXECUTED, command, null);
    }

    public static CommandOutcome unknown(final String command) {
        return new CommandOutcome(Status.UNKNOWN_COMMAND, command, null);
    }

    public static CommandOutcome denied(final String command) {
        return new CommandOutcome(Status.DENIED, command, null);
    }

    public static CommandOutcome invalid(final String command, final String usage) {
        return new CommandOutcome(Status.INVALID_ARGUMENTS, command, usage);
    }

    public Status getStatus() { return status; }
    public String getCommand() { return command; }
    /** Usage or other adapter-neutral detail, when applicable. */
    public String getDetail() { return detail; }
}
