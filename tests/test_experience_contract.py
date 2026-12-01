import copy
import json
import pathlib
import sys
import tempfile
import unittest
import zipfile

ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/"ci"/"modular"))
from validate_experience import read_file,validate
from package_module import package

class ExperienceContractTest(unittest.TestCase):
    def test_default_schema(self):
        self.assertEqual(read_file()["minEngineApi"],1)
    def test_reject_bad_geometry_and_code_fields(self):
        cases=[("navigation","textSize",999),("navigation","padding",True),
               ("home","railHeight",-1),("home","heroLeft","125")]
        for section,key,value in cases:
            data=copy.deepcopy(read_file())
            data[section][key]=value
            with self.assertRaises(ValueError):validate(data)
        for key,value in [("minEngineApi",2),("schema",2),("script","nativeCall()")]:
            data=copy.deepcopy(read_file())
            data[key]=value
            with self.assertRaises(ValueError):validate(data)
    def test_screen_sections_are_independent_and_bounded(self):
        expected={"navigation","home","library","system","cinema"}
        self.assertEqual(set(read_file())-{"schema","id","minEngineApi"},expected)
        for section in expected:
            candidate=copy.deepcopy(read_file())
            key=next(iter(candidate[section]))
            candidate[section][key]=None
            with self.assertRaises(ValueError):validate(candidate)
        for section in expected:
            candidate=copy.deepcopy(read_file())
            candidate[section]["unauthorizedNativeAction"]="execute"
            with self.assertRaises(ValueError):validate(candidate)

    def test_deterministic_data_only_package(self):
        with tempfile.TemporaryDirectory() as folder:
            result,meta=package("experience-postlain","1.0.1","data",
                ROOT/"ci/modular/experience_postlain.json",folder,"Layout update")
            self.assertEqual(meta["activation"],"hot")
            with zipfile.ZipFile(result) as archive:
                self.assertEqual(archive.namelist(),["module.json","payload/data.json"])
                self.assertEqual(validate(json.loads(archive.read("payload/data.json"))),read_file())
if __name__=="__main__":unittest.main()
