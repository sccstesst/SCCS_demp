from sccs_ai.models import ZoneConfig
from sccs_ai.yolo_runner import resolve_sku


def test_resolve_sku_uses_config_for_custom_model_and_coco_map_for_demo():
    cfg = ZoneConfig()
    assert resolve_sku(0, cfg, demo_coco=False) == "PEPSI"
    assert resolve_sku(1, cfg, demo_coco=False) == "COCA"
    assert resolve_sku(39, cfg, demo_coco=True) == "PEPSI"
    assert resolve_sku(41, cfg, demo_coco=True) == "COCA"
    assert resolve_sku(67, cfg, demo_coco=True) == "SKU3"
    assert resolve_sku(99, cfg, model_names={99: "snack"}, demo_coco=False) == "SNACK"
