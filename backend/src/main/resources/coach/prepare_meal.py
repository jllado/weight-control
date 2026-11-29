"""Prepare a new Coach meal using only Python's standard library.

body, preview = prepare(meal, foods)
meal: date (YYYY-MM-DD), mealType, mealTime (local HH:MM), source, optional
durationMinutes (default 30) and notes. foods: ordered corrected items, each
with name, unit, quantity, reference (quantity + all NUTRIENTS), fruit,
addToCatalog and the six standard source/estimated pairs in SOURCES.
For a fraction of the reference use portionOfReference="2/3" instead of
quantity. For a matched food supply the original FOODS row as savedFood;
only its missing reference values and provenance need to be supplied.
For a material portion or composition assumption, add an assumption string.

Use preview for readable foods, portions, totals, assumptions and catalog
additions. Keep body internally with confirmed=False. After actual consent
submit that same body with confirmed=True. Retry with the same requestKey
and values; for reconstruction pass request_key=body["requestKey"].
validate(body) independently checks the final wire shape, rounding and totals.
Food identity, portion interpretation, source truth and consent need evidence
from the conversation and lookups. This module makes no estimates or writes.
"""

from datetime import date, datetime
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP, localcontext
from fractions import Fraction
import re
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo


MACROS = ("calories", "proteinGrams", "carbohydrateGrams", "fatGrams")
NUTRIENTS = MACROS + ("vitaminDMicrograms", "magnesiumMilligrams", "omega3Milligrams",
                      "epaDhaMilligrams", "alaMilligrams", "fiberGrams", "saltGrams", "saturatedFatGrams")
SOURCES = {
    "nutrientSource": ("nutrientsEstimated", NUTRIENTS[:7]),
    "epaDhaSource": ("epaDhaEstimated", ("epaDhaMilligrams",)),
    "alaSource": ("alaEstimated", ("alaMilligrams",)),
    "fiberSource": ("fiberEstimated", ("fiberGrams",)),
    "saltSource": ("saltEstimated", ("saltGrams",)),
    "saturatedFatSource": ("saturatedFatEstimated", ("saturatedFatGrams",)),
}
PROVENANCE = set(SOURCES) | {flag for flag, _ in SOURCES.values()}
MEAL_FIELDS = {"date", "mealType", "mealTime", "source", "durationMinutes", "notes"}
DISH_FIELDS = {"name", "quantity", "unit", "reference", "addToCatalog", "fruit"} | PROVENANCE
REF_FIELDS = {"quantity", *NUTRIENTS}
UNITS = {"GRAM", "MILLILITRE", "SERVING", "UNIT"}
INT_MAX = 2147483647
NUTRIENT_MAX = Decimal("99999999.99")
QUANTITY_MAX = Decimal("99999999.999")


def _keys(obj, allowed, required, where):
    if not isinstance(obj, dict):
        raise ValueError(f"{where} needs an object")
    extra = set(obj) - allowed
    missing = required - set(obj)
    if extra or missing:
        raise ValueError(f"{where}: unexpected fields {sorted(extra)}, missing fields {sorted(missing)}")


def _text(value, field, limit=None):
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} needs nonblank text")
    if limit is not None and len(value.encode("utf-16-le")) > 2 * limit:
        raise ValueError(f"{field} exceeds {limit} characters")
    return value


def _flag(value, field):
    if type(value) is not bool:
        raise ValueError(f"{field} needs a boolean")
    return value


def _decimal(value, field):
    try:
        result = Decimal(str(value))
    except (ValueError, InvalidOperation) as error:
        raise ValueError(f"{field} needs a decimal value") from error
    if not result.is_finite():
        raise ValueError(f"{field} needs a finite value")
    return result


def _amount(value, field, *, wire=False):
    if wire and type(value) not in (int, float):
        raise ValueError(f"{field} needs a JSON number")
    number = _decimal(value, field)
    if field == "quantity":
        maximum, places = QUANTITY_MAX, 3
        if number <= 0:
            raise ValueError("quantity must be positive")
    elif field == "calories":
        maximum, places = INT_MAX, 0
    else:
        maximum, places = NUTRIENT_MAX, 2
    if number < 0 or number > maximum or number != number.quantize(Decimal(1).scaleb(-places)):
        raise ValueError(f"Invalid range or decimal precision for {field}: {value}")
    return number


def _json_number(value):
    return int(value) if value == value.to_integral_value() else float(value)


def _meal(meal):
    _keys(meal, MEAL_FIELDS, {"date", "mealType", "mealTime", "source"}, "meal")
    day = _text(meal["date"], "date")
    meal_date = date.fromisoformat(day)
    if meal_date.isoformat() != day:
        raise ValueError("date must be YYYY-MM-DD")
    if meal_date > datetime.now(ZoneInfo("Europe/Madrid")).date():
        raise ValueError("Meal date cannot be in the future")
    if meal["mealType"] not in ("BREAKFAST", "LUNCH", "DINNER", "SNACK"):
        raise ValueError("Unknown mealType")
    if not re.fullmatch(r"(?:[01][0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9](?:\.[0-9]{1,9})?)?", _text(meal["mealTime"], "mealTime")):
        raise ValueError("mealTime needs a valid local time")
    if meal["source"] not in ("MANUAL", "GPT_IMAGE_ESTIMATE"):
        raise ValueError("Unknown meal source")
    duration = meal.get("durationMinutes", 30)
    if type(duration) is not int or not 1 <= duration <= INT_MAX:
        raise ValueError("durationMinutes needs a positive integer")
    if meal.get("notes") is not None and not isinstance(meal["notes"], str):
        raise ValueError("notes must be text")
    return {**meal, "durationMinutes": duration}


def _reference(food, saved):
    known = saved.get("reference", {})
    supplied = food.get("reference", {})
    _keys(known, REF_FIELDS, set(), "saved reference")
    _keys(supplied, REF_FIELDS, set(), "reference")
    values = {**known, **supplied}
    _keys(values, REF_FIELDS, REF_FIELDS, "completed reference")
    ref = {key: _amount(values[key], key) for key in ("quantity", *NUTRIENTS)}
    for key, value in known.items():
        if value is not None and _amount(value, key) != ref[key]:
            raise ValueError(f"Saved reference {key} changed")
    return ref


def _saved_food(row):
    if not isinstance(row, dict) or not row.get("name"):
        raise ValueError("savedFood needs the original matching food")
    if row.get("reference") is not None:
        return row
    # Legacy foods use the recorded portion as their reference (normalizeDish in the app).
    known = {key: row.get(key) for key in NUTRIENTS}
    known["quantity"] = 1 if row.get("quantity") is None else row["quantity"]
    return {**row, "reference": known, "unit": row.get("unit") or "SERVING"}


def _provenance(food, saved):
    result = {}
    for source, (flag, nutrients) in SOURCES.items():
        value = _text(food.get(source, saved.get(source)), source, 500)
        estimated = _flag(food.get(flag, saved.get(flag)), flag)
        old_source, old_flag = saved.get(source), saved.get(flag)
        if saved:
            has_gap = any(saved["reference"].get(key) is None for key in nutrients)
            if has_gap and (source not in food or flag not in food):
                raise ValueError(f"Supply {source} and {flag} for the completed reference")
            if old_source and old_source.strip() and value != old_source and not (has_gap and old_source in value):
                raise ValueError(f"Keep the saved {source} when filling missing values")
            if old_flag is not None and estimated != old_flag and not (has_gap and estimated):
                raise ValueError(f"Keep the saved {flag} when filling missing values")
        result[source], result[flag] = value, estimated
    return result


def _dish(food):
    _keys(food, DISH_FIELDS | {"portionOfReference", "savedFood", "assumption"}, set(), "food")
    if ("quantity" in food) == ("portionOfReference" in food):
        raise ValueError("Supply either quantity or portionOfReference")
    saved = _saved_food(food["savedFood"]) if "savedFood" in food else {}
    name = _text(food.get("name", saved.get("name")), "name", 255)
    unit = food.get("unit", saved.get("unit"))
    if unit not in UNITS or (saved and unit != saved.get("unit")):
        raise ValueError(f"{name}: use the matching reference unit")
    register = _flag(food.get("addToCatalog", False), "addToCatalog")
    if saved and register:
        raise ValueError(f"{name} is already in the catalog")
    ref = _reference(food, saved)
    if "quantity" in food:
        qty = _amount(food["quantity"], "quantity")
    else:
        try:
            fraction = Fraction(str(food["portionOfReference"]))
        except (ValueError, ZeroDivisionError) as error:
            raise ValueError(f"{name}: portionOfReference needs a positive fraction") from error
        if fraction <= 0:
            raise ValueError(f"{name}: portionOfReference must be positive")
        # The API stores three decimal places. Scale nutrients from the transmitted quantity.
        portion = ref["quantity"] * Decimal(fraction.numerator) / Decimal(fraction.denominator)
        qty = _amount(portion.quantize(Decimal(".001"), rounding=ROUND_HALF_UP), "quantity")
    dish = {
        "name": name, "quantity": _json_number(qty), "unit": unit,
        "reference": {key: _json_number(value) for key, value in ref.items()},
        "fruit": _flag(food.get("fruit", saved.get("fruit")), "fruit"), "addToCatalog": register,
        **_provenance(food, saved),
    }
    for key in NUTRIENTS:
        quantum = Decimal(1) if key == "calories" else Decimal(".01")
        value = (ref[key] * qty / ref["quantity"]).quantize(quantum, rounding=ROUND_HALF_UP)
        dish[key] = _json_number(_amount(value, key))
    return dish


def validate(body):
    """Audit the exact outgoing object independently of construction. Return all twelve totals."""
    allowed = MEAL_FIELDS | set(MACROS) | {"dishes", "requestKey", "confirmed", "nutrientSchemaVersion"}
    _keys(body, allowed, allowed - {"notes"}, "prepared meal")
    _meal({key: body[key] for key in MEAL_FIELDS if key in body})
    _flag(body["confirmed"], "confirmed")
    if type(body["nutrientSchemaVersion"]) is not int or body["nutrientSchemaVersion"] != 4:
        raise ValueError("The prepared meal needs nutrientSchemaVersion 4")
    UUID(_text(body["requestKey"], "requestKey"))
    if not isinstance(body["dishes"], list) or not body["dishes"]:
        raise ValueError("The meal needs at least one food")

    totals = dict.fromkeys(NUTRIENTS, Decimal(0))
    for dish in body["dishes"]:
        fields = DISH_FIELDS | set(NUTRIENTS)
        _keys(dish, fields, fields, "prepared dish")
        name = _text(dish["name"], "name", 255)
        if dish["unit"] not in UNITS:
            raise ValueError(f"{name}: unknown unit")
        _flag(dish["addToCatalog"], "addToCatalog")
        _flag(dish["fruit"], "fruit")
        _provenance(dish, {})
        _keys(dish["reference"], REF_FIELDS, REF_FIELDS, "prepared reference")
        qty = _amount(dish["quantity"], "quantity", wire=True)
        ref_qty = _amount(dish["reference"]["quantity"], "quantity", wire=True)
        for key in NUTRIENTS:
            reference = _amount(dish["reference"][key], key, wire=True)
            actual = _amount(dish[key], key, wire=True)
            scale = 1 if key == "calories" else 100
            # Check HALF_UP using an exact rational, independent of Decimal preparation.
            exact = Fraction(reference) * Fraction(qty) * scale / Fraction(ref_qty)
            if int(exact + Fraction(1, 2)) != actual * scale:
                raise ValueError(f"{name}: {key} disagrees with the transmitted reference and quantity")
            totals[key] += actual
        for portion in (dish, dish["reference"]):
            if portion["saturatedFatGrams"] > portion["fatGrams"]:
                raise ValueError(f"{name}: saturated fat exceeds total fat")
            if dish["unit"] == "GRAM" and portion["proteinGrams"] > portion["quantity"]:
                raise ValueError(f"{name}: protein exceeds the edible portion weight")

    for key in MACROS:
        if _amount(body[key], key, wire=True) != totals[key]:
            raise ValueError(f"Meal {key} disagrees with the sum of its foods")
    return {key: _json_number(value) for key, value in totals.items()}


def prepare(meal, foods, *, request_key=None):
    """Return (unconfirmed JSON-ready body, preview) from the fully corrected roster."""
    with localcontext() as context:
        context.prec = 50
        body = _meal(meal)
        if not isinstance(foods, (list, tuple)) or not foods:
            raise ValueError("The meal needs an ordered list of foods")
        dishes = [_dish(food) for food in foods]
        body.update(requestKey=str(uuid4() if request_key is None else UUID(str(request_key))),
                    nutrientSchemaVersion=4, confirmed=False, dishes=dishes)
        for key in MACROS:
            total = sum(Decimal(str(dish[key])) for dish in dishes)
            body[key] = _json_number(_amount(total, key))
        totals = validate(body)
    portions = []
    assumptions = []
    for food, dish in zip(foods, dishes):
        item = {key: dish[key] for key in ("name", "quantity", "unit")}
        if "portionOfReference" in food:
            item["portionOfReference"] = str(food["portionOfReference"])
        if "assumption" in food:
            assumptions.append(_text(food["assumption"], "assumption"))
        portions.append(item)
    preview = {key: body[key] for key in ("date", "mealType", "mealTime", "durationMinutes")}
    preview.update(foods=portions, totals=totals, assumptions=assumptions,
                   catalogAdditions=[dish["name"] for dish in dishes if dish["addToCatalog"]])
    return body, preview
