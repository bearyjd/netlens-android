"""Verify review evidence stays attached to the exact GitHub PR head."""

import json
import unittest
from unittest.mock import patch

import deliver_diagnostic_slice as delivery


class PublishReviewTest(unittest.TestCase):
    def setUp(self):
        self.review = {
            "verdict": "approved",
            "baseline": "a" * 40,
            "candidate": "b" * 40,
            "checks": ["Focused regression tests"],
            "skips": [],
        }
        self.pr = {
            "number": 1,
            "url": "https://github.com/bearyjd/netlens-android/pull/1",
            "state": "OPEN",
            "headRefOid": self.review["candidate"],
            "baseRefName": "master",
            "body": "Human-written description",
        }

    @patch.object(delivery.subprocess, "run")
    def test_updates_existing_pr_with_latest_review(self, run):
        old_review = {**self.review, "candidate": "c" * 40}
        self.pr["body"] = delivery.reviewed_body(self.pr["body"], old_review)
        delivery.publish_review(self.pr, "master", self.review["candidate"], self.review)

        run.assert_called_once()
        body = json.loads(run.call_args.kwargs["input"])["body"]
        self.assertIn("Human-written description", body)
        self.assertNotIn(old_review["candidate"], body)
        self.assertEqual(body.count(delivery.REVIEW_BEGIN), 1)
        self.assertIn(delivery.review_section(self.review), body)

    @patch.object(delivery.subprocess, "run")
    def test_already_published_review_is_read_only(self, run):
        self.pr["body"] = delivery.reviewed_body(self.pr["body"], self.review)
        delivery.publish_review(self.pr, "master", self.review["candidate"], self.review)
        run.assert_not_called()

    @patch.object(delivery.subprocess, "run")
    def test_stale_head_is_blocked_before_writing(self, run):
        self.pr["headRefOid"] = "c" * 40
        with self.assertRaises(delivery.Blocked):
            delivery.publish_review(self.pr, "master", self.review["candidate"], self.review)
        run.assert_not_called()
