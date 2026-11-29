"""Portable preflight regressions. Nutrient values below are synthetic test inputs."""
import copy
from datetime import datetime, timedelta, timezone
import importlib.util
import json
from pathlib import Path
import unittest
from unittest.mock import patch
from uuid import UUID

program = Path(__file__).resolve().parents[2] / "backend/src/main/resources/coach/prepare_meal.py"
spec = importlib.util.spec_from_file_location("meal_preflight", program)
preflight = importlib.util.module_from_spec(spec)
spec.loader.exec_module(preflight)

MEAL = {"date": "2026-11-27", "mealType": "DINNER", "mealTime": "23:30", "source": "MANUAL"}
SOURCE = {
    "nutrientSource": "Fixture label", "nutrientsEstimated": False,
    "epaDhaSource": "Fixture fish analysis", "epaDhaEstimated": False,
    "alaSource": "Fixture seed analysis", "alaEstimated": False,
    "fiberSource": "Fixture fiber", "fiberEstimated": False,
    "saltSource": "Fixture salt", "saltEstimated": False,
    "saturatedFatSource": "Fixture fat", "saturatedFatEstimated": False,
}


def food(name, qty, kcal, unit="SERVING", ref_qty=1):
    reference = {
        "quantity": ref_qty, "calories": kcal, "proteinGrams": 4.25,
        "carbohydrateGrams": 10, "fatGrams": 3.75, "vitaminDMicrograms": 0.05,
        "magnesiumMilligrams": 5.5, "omega3Milligrams": 100,
        "epaDhaMilligrams": 77.05, "alaMilligrams": 12.15,
        "fiberGrams": 1.25, "saltGrams": 0.55, "saturatedFatGrams": 1.35,
    }
    return {"name": name, "quantity": qty, "unit": unit, "reference": reference,
            "fruit": False, "addToCatalog": False, **SOURCE}


def dinner():
    noodles = food("Chicken yakisoba", 1, 500, "GRAM", 360)
    del noodles["quantity"]
    noodles["portionOfReference"] = "2/3"
    noodles["assumption"] = "The full yakisoba portion is estimated at 360 g."
    return [food("California roll", 4, 41, "UNIT"), food("Miso soup", 1, 54), noodles,
            food("Protein milk", 2, 132), food("Cereal", 60, 321, "GRAM", 100)]


class MealPreparationTest(unittest.TestCase):
    def setUp(self):
        # Fix the instant, leaving the application's choice of time zone in effect.
        self.instant = datetime(2026, 11, 28, 12, tzinfo=timezone.utc)
        clock = patch.object(preflight, "datetime")
        self.addCleanup(clock.stop)
        clock.start().now.side_effect = lambda zone: self.instant.astimezone(zone)

    def test_future_dates_are_rejected_until_madrid_midnight_in_winter_and_summer(self):
        for midnight in (datetime(2026, 11, 27, 23, tzinfo=timezone.utc),
                         datetime(2026, 7, 12, 22, tzinfo=timezone.utc)):
            with self.subTest(midnight=midnight):
                self.instant = midnight - timedelta(seconds=1)
                today = midnight.date()
                tomorrow = (today + timedelta(days=1)).isoformat()
                body, _ = preflight.prepare({**MEAL, "date": today.isoformat()}, dinner())
                with self.assertRaisesRegex(ValueError, "future"):
                    preflight.prepare({**MEAL, "date": tomorrow}, dinner())
                with self.assertRaisesRegex(ValueError, "future"):
                    preflight.validate({**body, "confirmed": True, "date": tomorrow})
                self.instant = midnight
                body, preview = preflight.prepare({**MEAL, "date": tomorrow}, dinner())
                self.assertEqual(tomorrow, preview["date"])
                self.assertEqual(preview["totals"], preflight.validate({**body, "confirmed": True}))

    def test_confirmed_body_matches_the_dinner_read_back_from_mariadb(self):
        fixture = Path(__file__).resolve().parents[2] / "backend/src/test/resources/coach/corrected-dinner.json"
        confirmed = json.loads(fixture.read_text())
        body, _ = preflight.prepare(MEAL, dinner(), request_key=confirmed["requestKey"])
        self.assertFalse(body["confirmed"])
        self.assertEqual(confirmed, {**body, "confirmed": True})

    def test_corrected_quantities_make_one_frozen_ready_to_confirm_dinner(self):
        original = dinner()
        body, preview = preflight.prepare(MEAL, original)
        self.assertEqual(original, dinner())
        self.assertEqual([4, 1, 240, 2, 60], [row["quantity"] for row in body["dishes"]])
        self.assertEqual([164, 54, 333, 264, 193], [row["calories"] for row in body["dishes"]])
        self.assertEqual(1008, body["calories"])
        self.assertEqual(35.13, body["proteinGrams"])  # 17 + 4.25 + 2.83 + 8.5 + 2.55
        self.assertEqual(826.67, preview["totals"]["omega3Milligrams"])
        self.assertEqual("23:30", preview["mealTime"])
        self.assertEqual(12, len(preview["totals"]))
        self.assertEqual(["The full yakisoba portion is estimated at 360 g."], preview["assumptions"])
        self.assertEqual([], preview["catalogAdditions"])
        self.assertNotIn("requestKey", preview)
        self.assertFalse(body["confirmed"])
        self.assertEqual(str(UUID(body["requestKey"])), body["requestKey"])
        self.assertEqual((body, preview), preflight.prepare(MEAL, original, request_key=body["requestKey"]))
        self.assertEqual(preview["totals"], preflight.validate(json.loads(json.dumps(body))))
        posted = {**body, "confirmed": True}
        self.assertEqual(preview["totals"], preflight.validate(posted))

    def test_corrections_replace_only_intended_quantities_and_generate_fresh_key(self):
        rows = dinner()
        rows[3]["quantity"], rows[4]["quantity"] = 1, 30
        old_body, _ = preflight.prepare({**MEAL, "mealTime": "21:00"}, rows)
        new_body, _ = preflight.prepare(MEAL, dinner())
        self.assertEqual(old_body["dishes"][:3], new_body["dishes"][:3])
        self.assertEqual([1, 30], [d["quantity"] for d in old_body["dishes"][-2:]])
        self.assertNotEqual(old_body["requestKey"], new_body["requestKey"])

    def test_fraction_uses_transmitted_quantity_and_half_up(self):
        item = food("Half", "0.5", 5)
        body, _ = preflight.prepare(MEAL, [item])
        self.assertEqual(3, body["dishes"][0]["calories"])
        self.assertEqual(2.13, body["dishes"][0]["proteinGrams"])
        item.pop("quantity")
        item["portionOfReference"] = "2/3"
        item["reference"]["calories"] = 2000
        body, _ = preflight.prepare(MEAL, [item])
        self.assertEqual(.667, body["dishes"][0]["quantity"])
        self.assertEqual(1334, body["calories"])

    def test_repeated_recipe_portions_preserve_each_row_and_total_cereal_once(self):
        serving = [food("Protein", 15, 310, "GRAM", 100), food("Oats", 40, 370, "GRAM", 100),
                   food("Nuts", 15, 605, "GRAM", 100), food("Flakes", 30, 353, "GRAM", 100),
                   food("Milk", 250, 52, "MILLILITRE", 100)]
        body, preview = preflight.prepare(MEAL, dinner()[:3] + serving + serving)
        self.assertEqual(13, len(body["dishes"]))
        self.assertEqual(body["dishes"][3:8], body["dishes"][8:])
        self.assertEqual(60, sum(f["quantity"] for f in preview["foods"] if f["name"] == "Flakes"))
        self.assertEqual(164 + 54 + 333 + 2 * (47 + 148 + 91 + 106 + 130), body["calories"])

    def test_saved_food_fills_only_missing_values_and_preserves_provenance(self):
        saved = food("Saved cereal", 100, 321, "GRAM", 100)
        saved["reference"]["alaMilligrams"] = None
        saved["alaSource"] = saved["alaEstimated"] = None
        item = {"savedFood": saved, "quantity": 60, "reference": {"alaMilligrams": 11.25},
                "alaSource": "Model estimate using comparable grain composition", "alaEstimated": True}
        body, _ = preflight.prepare(MEAL, [item])
        dish = body["dishes"][0]
        self.assertEqual(6.75, dish["alaMilligrams"])
        self.assertEqual("Fixture fish analysis", dish["epaDhaSource"])
        self.assertEqual(100, dish["reference"]["quantity"])
        self.assertFalse(dish["addToCatalog"])
        for change in ({"reference": {"proteinGrams": 5}}, {"unit": "UNIT"},
                       {"epaDhaSource": "Different source"}, {"addToCatalog": True}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                preflight.prepare(MEAL, [{**item, **change}])

    def test_absent_saved_reference_uses_its_recorded_portion_and_never_invents_missing_values(self):
        row = food("Legacy cereal", 40, 140, "GRAM", 40)
        reference = row.pop("reference")
        row.update(reference, reference=None, saltGrams=None, saltSource=" ", saltEstimated=None)
        item = {"quantity": 60, "savedFood": row, "reference": {"saltGrams": 0.8},
                "saltSource": "Comparable cereal label", "saltEstimated": True}
        body, _ = preflight.prepare(MEAL, [item])
        self.assertEqual(40, body["dishes"][0]["reference"]["quantity"])
        self.assertEqual(210, body["calories"])
        self.assertEqual(1.2, body["dishes"][0]["saltGrams"])
        with self.assertRaises(ValueError):
            preflight.prepare(MEAL, [{**item, "reference": {"saltGrams": 0.8, "calories": 180}}])
        with self.assertRaises(ValueError):
            preflight.prepare(MEAL, [{"quantity": 60, "savedFood": row}])
        row.update(quantity=None, unit=None)
        body, _ = preflight.prepare(MEAL, [{**item, "quantity": 2}])
        self.assertEqual("SERVING", body["dishes"][0]["unit"])
        self.assertEqual(1, body["dishes"][0]["reference"]["quantity"])

    def test_filling_a_saved_nutrient_requires_explicit_source_and_flag_for_the_gap(self):
        saved = food("Rice", 1, 175)
        saved["reference"]["omega3Milligrams"] = None
        item = {"savedFood": saved, "quantity": 1, "reference": {"omega3Milligrams": 12}}
        with self.assertRaises(ValueError):
            preflight.prepare(MEAL, [item])
        item.update(nutrientSource="Fixture label + comparable rice composition", nutrientsEstimated=True)
        body, _ = preflight.prepare(MEAL, [item])
        self.assertEqual(12, body["dishes"][0]["omega3Milligrams"])
        self.assertEqual(item["nutrientSource"], body["dishes"][0]["nutrientSource"])

    def test_rejects_missing_sources_invalid_bounds_and_unusable_inputs(self):
        for key, value in [("saltSource", " "), ("fiberEstimated", None), ("name", ""),
                           ("saturatedFatSource", "x" * 501), ("quantity", .0001),
                           ("quantity", "NaN"), ("quantity", 0), ("unit", "PLATE"), ("extra", 7)]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                preflight.prepare(MEAL, [{**food("Known", 1, 10), key: value}])
        for key, value in [("calories", 8.2), ("saturatedFatGrams", 4), ("saltGrams", None),
                           ("proteinGrams", 100000000), ("magnesiumMilligrams", .333)]:
            item = food("Known", 1, 10)
            item["reference"][key] = value
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                preflight.prepare(MEAL, [item])
        for key, value in [("mealTime", "24:01"), ("date", "2026-11-31"), ("source", "UNKNOWN"),
                           ("notes", 5), ("durationMinutes", 0), ("rating", 7)]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                preflight.prepare({**MEAL, key: value}, dinner())

    def test_final_audit_rejects_tampered_dishes_and_meal_totals(self):
        original, _ = preflight.prepare(MEAL, dinner())
        for key, value in [("saltGrams", 0), ("proteinGrams", 9), ("nutrientsEstimated", "false"),
                           ("alaSource", ""), ("quantity", 100000000), ("addToCatalog", 1)]:
            body = copy.deepcopy(original)
            body["dishes"][0][key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                preflight.validate(body)
        for key, value in [("calories", 1000), ("proteinGrams", 39), ("epaDhaMilligrams", 92)]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                preflight.validate({**original, key: value})


if __name__ == "__main__":
    unittest.main()
