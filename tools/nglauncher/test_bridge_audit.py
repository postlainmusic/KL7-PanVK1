import importlib.util
import pathlib
import unittest

PATH = pathlib.Path(__file__).resolve().parent / "bridge_audit.py"
spec = importlib.util.spec_from_file_location("bridge_audit", PATH)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class BridgeAuditTests(unittest.TestCase):
    def test_capacity_is_derived_from_caller_store(self):
        asm = """
  2a51b40: b9403be9 ldr w9, [sp, #0x38]
  2a51b48: 52800108 mov w8, #0x8
  2a51b4c: b90242c9 str w9, [x22, #0x240]
  2a51b50: b90246c8 str w8, [x22, #0x244]
  2a51b54: 9418d407 bl 0x3086b70 <vkGetSwapchainImagesKHR@plt>
"""
        match = mod.infer_image_capacity(asm)
        self.assertEqual(match["capacity"], 8)
        self.assertEqual(match["count_store_offset_hex"], "0x244")

    def test_no_call_no_claim(self):
        self.assertIsNone(mod.infer_image_capacity("mov w8, #0x8"))

    def test_wrong_register_no_claim(self):
        asm = """
  2a51b48: 52800108 mov w8, #0x8
  2a51b50: b90246c9 str w9, [x22, #0x244]
  2a51b54: 9418d407 bl 0x3086b70 <vkGetSwapchainImagesKHR@plt>
"""
        self.assertIsNone(mod.infer_image_capacity(asm))

    def test_symbol_parser(self):
        s = "301077: 0000000002a51858 1436 FUNC LOCAL DEFAULT 15 _ZN4rageL15CreateSwapchainEv"
        self.assertEqual(mod.parse_engine_symbol(s), (0x2a51858, 1436))

    def test_symbol_absent(self):
        self.assertIsNone(mod.parse_engine_symbol("no symbols"))


if __name__ == "__main__":
    unittest.main()
