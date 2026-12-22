"""Source-level safeguards for the approved light-theme follow-up."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main"
UI = MAIN / "java/com/kedevjimmy/pesatrack/ui"
DRAWABLE = MAIN / "res/drawable"
NS = "{http://schemas.android.com/apk/res/android}"


class SageThemeRefinementContract(unittest.TestCase):
    def test_wellness_uses_white_surface_but_profile_cover_remains(self):
        source = (UI / "screens/ProfileEditorialHome.kt").read_text()
        wellness = source.split("internal fun ProfileNairobiWellnessFeature", 1)[1].split("@Composable", 1)[0]
        self.assertIn(".background(MaterialTheme.colorScheme.surface)", wellness)
        self.assertNotIn("Image(", wellness)
        self.assertIn("ProfileCoverHeader(name, avatar, back, personal)", source)

    def test_heroes_reuse_existing_transparent_art(self):
        for file, artwork in (("BrownHomeComponents", "skyline"), ("ApprovedAccountsSurface", "bank"),
                              ("ApprovedCoffeePlanOverview", "savings")):
            with self.subTest(file=file):
                self.assertIn(f"R.drawable.ivory_{artwork}", (UI / "screens" / f"{file}.kt").read_text())
                self.assertTrue(ET.parse(DRAWABLE / f"ivory_{artwork}.xml").getroot().findall("path"))
        activity = (UI / "screens/BrownActivityPresentation.kt").read_text()
        self.assertIn("RecordedOutflowPolicy.available", activity)
        self.assertIn("SageHeroArtwork(R.drawable.transaction_hero_investment)",
                      (UI / "screens/InvestmentPortfolioContent.kt").read_text())
        self.assertTrue((MAIN / "res/drawable-nodpi/transaction_hero_investment.webp").is_file())
        helper = (UI / "theme/SageHeroArtwork.kt").read_text()
        self.assertIn("Box(Modifier.matchParentSize())", helper)
        self.assertIn("contentDescription = null", helper)

    def test_removed_assets_have_no_remaining_resource_references(self):
        old = ("accounts_balance_building", "home_brown_money_hero",
               "home_brown_monthly_coins", "investment_growth_hero",
               "plan_coffee_notebook", "profile_money_wellness_nairobi")
        files = [p for p in MAIN.rglob("*") if p.suffix in (".kt", ".xml")]
        content = "\n".join(p.read_text() for p in files)
        for name in old:
            self.assertNotIn(f"R.drawable.{name}", content)
            self.assertNotIn(f"@drawable/{name}", content)
            self.assertFalse((MAIN / f"res/drawable-nodpi/{name}.webp").exists())

    def test_launcher_uses_shared_mark_and_svg_matches(self):
        launcher = ET.parse(DRAWABLE / "ic_pesatrack_launcher.xml").getroot()
        self.assertIn("@drawable/ic_pesatrack_home_mark",
                      [item.get(NS + "drawable") for item in launcher])
        paths = ET.parse(DRAWABLE / "ic_pesatrack_home_mark.xml").getroot()
        svg = ET.parse(ROOT / "docs/assets/pesatrack-mark.svg").getroot()
        svg_paths = svg.findall("{http://www.w3.org/2000/svg}path")
        self.assertEqual([(p.get(NS + "fillColor"), p.get(NS + "pathData")) for p in paths],
                         [(p.get("fill"), p.get("d")) for p in svg_paths])

    def test_fixed_headers_use_shared_opaque_treatment(self):
        scaffold = (UI / "components/AppScaffold.kt").read_text()
        self.assertEqual(scaffold.count(".sageHeaderBackground("), 1)
        self.assertEqual(scaffold.count(".waveHeader("), 1)
        activity = (UI / "screens/BrownActivityPresentation.kt").read_text()
        self.assertIn(".waveHeader()", activity)
        self.assertIn("drawRect(canvas)", (UI / "theme/SageAppBackground.kt").read_text())


if __name__ == "__main__":
    unittest.main()
