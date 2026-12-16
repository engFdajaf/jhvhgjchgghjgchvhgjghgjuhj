import inspect
import sys
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import porn_filter
from porn_filter import classify_detections


class ClassifyDetectionsTests(unittest.TestCase):
    def test_explicit_threshold_boundaries_are_inclusive(self):
        cases = (
            ("FEMALE_GENITALIA_EXPOSED", 0.82),
            ("MALE_GENITALIA_EXPOSED", 0.82),
            ("ANUS_EXPOSED", 0.85),
        )
        for label, threshold in cases:
            with self.subTest(label=label):
                self.assertEqual(classify_detections([{"class": label, "score": threshold}]), "explicit")

    def test_medium_confidence_explicit_regions_are_flagged_without_auto_ban(self):
        cases = (
            ("FEMALE_GENITALIA_EXPOSED", 0.81),
            ("MALE_GENITALIA_EXPOSED", 0.81),
            ("ANUS_EXPOSED", 0.84),
        )
        for label, score in cases:
            with self.subTest(label=label):
                self.assertEqual(classify_detections([{"class": label, "score": score}]), "nudity")

    def test_nudity_threshold_boundaries_are_inclusive(self):
        cases = (
            ("FEMALE_GENITALIA_EXPOSED", 0.45),
            ("MALE_GENITALIA_EXPOSED", 0.45),
            ("ANUS_EXPOSED", 0.50),
            ("FEMALE_BREAST_EXPOSED", 0.68),
            ("BUTTOCKS_EXPOSED", 0.72),
        )
        for label, threshold in cases:
            with self.subTest(label=label):
                self.assertEqual(classify_detections([{"class": label, "score": threshold}]), "nudity")

    def test_scores_below_nudity_threshold_are_not_classified(self):
        cases = (
            ("FEMALE_GENITALIA_EXPOSED", 0.4499),
            ("MALE_GENITALIA_EXPOSED", 0.4499),
            ("ANUS_EXPOSED", 0.4999),
            ("FEMALE_BREAST_EXPOSED", 0.6799),
            ("BUTTOCKS_EXPOSED", 0.7199),
        )
        for label, score in cases:
            with self.subTest(label=label):
                self.assertIsNone(classify_detections([{"class": label, "score": score}]))

    def test_other_nudenet_classes_are_ignored(self):
        detections = [
            {"class": "FEMALE_BREAST_COVERED", "score": 0.99},
            {"class": "FACE_FEMALE", "score": 0.99},
            {"class": "ARMPITS_EXPOSED", "score": 1.0},
            {"class": "BELLY_EXPOSED", "score": 1.0},
        ]
        self.assertIsNone(classify_detections(detections))

    def test_explicit_result_takes_precedence_over_nudity(self):
        detections = [
            {"class": "FEMALE_BREAST_EXPOSED", "score": 0.99},
            {"class": "ANUS_EXPOSED", "score": 0.85},
        ]
        self.assertEqual(classify_detections(detections), "explicit")

    def test_malformed_detections_are_ignored(self):
        detections = [
            None,
            "not a detection",
            [],
            {},
            {"class": "ANUS_EXPOSED"},
            {"class": "ANUS_EXPOSED", "score": "bad"},
            {"class": "ANUS_EXPOSED", "score": float("nan")},
            {"class": "ANUS_EXPOSED", "score": float("inf")},
            {"class": 42, "score": 1.0},
            {"class": "ANUS_EXPOSED", "score": True},
        ]
        self.assertIsNone(classify_detections(detections))
        self.assertIsNone(classify_detections(None))
        self.assertIsNone(classify_detections({"class": "ANUS_EXPOSED", "score": 1.0}))


class DetectorWarmupTests(unittest.TestCase):
    def test_preload_constructs_detector_once_without_running_inference(self):
        constructions = []

        class FakeDetector:
            def __init__(self):
                constructions.append("created")

            def detect(self, _image):
                raise AssertionError("preload must not run inference")

        fake_nudenet = SimpleNamespace(NudeDetector=FakeDetector)
        with patch.object(porn_filter, "_DETECTOR", None), patch.dict(
            sys.modules,
            {"nudenet": fake_nudenet},
        ):
            porn_filter.preload_detector()
            porn_filter.preload_detector()

        self.assertEqual(constructions, ["created"])

    def test_video_sampling_default_is_30_frames(self):
        default_frames = inspect.signature(porn_filter.classify_video_bytes).parameters[
            "max_frames"
        ].default
        self.assertEqual(default_frames, 30)


if __name__ == "__main__":
    unittest.main()
