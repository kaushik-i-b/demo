"""Tests for V2 workspace guided-flow state machine."""

from __future__ import annotations

from app.application.services.workspace_service import WorkspaceService


def test_workspace_state_no_startup():
    assert (
        WorkspaceService.determine_state(
            has_startup=False,
            has_search_profile=False,
            has_plan_waiting=False,
            has_running_job=False,
            has_completed_job=False,
        )
        == "no_startup"
    )


def test_workspace_state_needs_search_after_startup():
    assert (
        WorkspaceService.determine_state(
            has_startup=True,
            has_search_profile=False,
            has_plan_waiting=False,
            has_running_job=False,
            has_completed_job=False,
        )
        == "needs_search"
    )


def test_workspace_state_prioritizes_running_over_plan_review():
    assert (
        WorkspaceService.determine_state(
            has_startup=True,
            has_search_profile=True,
            has_plan_waiting=True,
            has_running_job=True,
            has_completed_job=False,
        )
        == "sourcing_running"
    )


def test_workspace_state_needs_plan_review():
    assert (
        WorkspaceService.determine_state(
            has_startup=True,
            has_search_profile=True,
            has_plan_waiting=True,
            has_running_job=False,
            has_completed_job=False,
        )
        == "needs_plan_review"
    )


def test_workspace_state_completed_before_active():
    assert (
        WorkspaceService.determine_state(
            has_startup=True,
            has_search_profile=True,
            has_plan_waiting=False,
            has_running_job=False,
            has_completed_job=True,
        )
        == "sourcing_completed"
    )


def test_workspace_state_active_default():
    assert (
        WorkspaceService.determine_state(
            has_startup=True,
            has_search_profile=True,
            has_plan_waiting=False,
            has_running_job=False,
            has_completed_job=False,
        )
        == "active"
    )
