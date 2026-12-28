"""Build the bilingual crop reference from the bundled species and translations.

Run with --check to compare the generated pages and verify the handwritten guides.
The guides in era_wiki/entries are edited in place, not regenerated here.
"""
from __future__ import annotations

import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'assets/mhera'
WIKI = ASSETS / 'era_wiki'
SPECIES = ROOT / 'src/common/src/main/resources/data/mhera/mhera_crops/species'
LEGACY = ROOT / 'src/minecraft/shared/src/main/java/com/machinera/mhera/world/CropLegacy.java'
LANGUAGES = ('zh_cn', 'en_us')


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


CROPS = {file.stem: read(file) for file in sorted(SPECIES.glob('*.json'))}
CROSSES = {key: crop['cross'] for key, crop in CROPS.items() if 'cross' in crop}
# The two loaders register only these named blocks. The rest share crop_carrier.
NAMED = set(re.findall(r'"mhera:(\w+)"', LEGACY.read_text().split('Set.of(')[1].split(');')[0]))

GROUPS = {
    'fibers': ('纤维、树脂与果实', 'Fibers, resin and fruit', 'mhera:resin_fiber',
               'sticky_reed flax resin_grass filter_cotton oil_berries bobs_yer_uncle_ranks_berries blackthorn'),
    'garden': ('花卉与田间感应', 'Flowers and field sensors', 'minecraft:cyan_dye',
               'cyazint venomilia red_wheat shining drought_flower field_bell eating_plant'),
    'produce': ('动物产物与防护', 'Animal products and defenses', 'minecraft:leather',
                'egg_plant corpse_plant meat_rose corium spidernip slime_plant creeper_weed'),
    'minerals': ('金属与钻石', 'Metals and diamonds', 'minecraft:gold_nugget',
                 'cyprium stagnium ferru plumbiscus aurelia diareed'),
    'exotic': ('疣类与异界作物', 'Warts and exotic crops', 'minecraft:ender_pearl',
               'terra_wart milk_wart blazereed withereed ender_blossom tearstalks')
}
FOUNDERS = {
    'crops': ('粮食与果蔬', 'Food crops', 'wheat beetroots carrots potato melon pumpkin'),
    'plants': ('甘蔗、可可与花卉', 'Cane, cocoa and flowers', 'reed cocoa dandelion poppy tulip'),
    'fungi': ('菌类与下界疣', 'Mushrooms and wart', 'brown_mushroom red_mushroom nether_wart'),
    'trees': ('树苗', 'Saplings',
              'oak_sapling birch_sapling spruce_sapling jungle_sapling acacia_sapling dark_oak_sapling')
}
FOUNDING = {k: group for group, (_, _, keys) in FOUNDERS.items() for k in keys.split()}
OTHER_OUTPUTS = {'cyazint': 'minecraft:magenta_dye', 'venomilia': 'mhera:potent_pollen',
                 'withereed': 'minecraft:charcoal'}
PRODUCT_LINKS = {
    'resin': 'rubber', 'small_copper_dust': 'copper_plate', 'small_lead_dust': 'lead_ore',
    'small_tin_dust': 'tin_ore', 'small_diamond_dust': 'diamond_dust',
}
# Localized labels for vanilla seeds, substrates and harvests used by the bundled species.
VANILLA = {
    'dirt': '泥土', 'clay': '黏土块', 'gravel': '沙砾', 'sandstone': '砂岩', 'sand': '沙子',
    'emerald_block': '绿宝石块', 'dark_oak_log': '深色橡木原木', 'redstone_block': '红石块',
    'glowstone': '荧石', 'sponge': '海绵', 'moss_block': '苔藓块', 'bone_block': '骨块',
    'hay_block': '干草捆', 'soul_sand': '灵魂沙', 'red_wool': '红色羊毛', 'brown_wool': '棕色羊毛',
    'cobweb': '蜘蛛网', 'copper_block': '铜块', 'iron_block': '铁块', 'gold_block': '金块',
    'diamond_block': '钻石块', 'snow_block': '雪块', 'magma_block': '岩浆块', 'soul_soil': '灵魂土',
    'end_stone': '末地石', 'crying_obsidian': '哭泣的黑曜石',
    'string': '线', 'ink_sac': '墨囊', 'cyan_dye': '青色染料', 'magenta_dye': '品红色染料',
    'redstone': '红石粉', 'glowstone_dust': '荧石粉', 'orange_dye': '橙色染料', 'lime_dye': '黄绿色染料',
    'egg': '鸡蛋', 'rotten_flesh': '腐肉', 'porkchop': '生猪排', 'leather': '皮革',
    'spider_eye': '蜘蛛眼', 'slime_ball': '黏液球', 'gunpowder': '火药', 'iron_nugget': '铁粒',
    'gold_nugget': '金粒', 'diamond': '钻石', 'blaze_powder': '烈焰粉', 'coal': '煤炭',
    'charcoal': '木炭', 'ender_pearl': '末影珍珠', 'ghast_tear': '恶魂之泪',
    'wheat_seeds': '小麦种子', 'wheat': '小麦', 'beetroot_seeds': '甜菜种子', 'beetroot': '甜菜',
    'carrot': '胡萝卜', 'potato': '马铃薯', 'melon_seeds': '西瓜种子', 'melon_slice': '西瓜片',
    'pumpkin_seeds': '南瓜种子', 'pumpkin': '南瓜', 'sugar_cane': '甘蔗', 'cocoa_beans': '可可豆',
    'dandelion': '蒲公英', 'poppy': '虞美人', 'orange_tulip': '橙色郁金香',
    'brown_mushroom': '棕色蘑菇', 'red_mushroom': '红色蘑菇', 'nether_wart': '下界疣',
    'oak_sapling': '橡树树苗', 'birch_sapling': '白桦树苗', 'spruce_sapling': '云杉树苗',
    'jungle_sapling': '丛林树苗', 'acacia_sapling': '金合欢树苗', 'dark_oak_sapling': '深色橡树树苗',
    'oak_log': '橡木原木', 'birch_log': '白桦原木', 'spruce_log': '云杉原木', 'jungle_log': '丛林原木',
    'acacia_log': '金合欢原木'
}
VANILLA_EN = {'redstone': 'Redstone Dust', 'porkchop': 'Raw Porkchop', 'slime_ball': 'Slimeball',
              'hay_block': 'Hay Bale', 'clay': 'Clay', 'snow_block': 'Snow Block'}
for metal in ('copper', 'gold', 'diamond', 'iron', 'emerald', 'redstone'):
    VANILLA_EN[metal + '_block'] = 'Block of ' + metal.title()


def link(target, text, anchor='overview'):
    return f'§<link;mhera:{target}#{anchor};{text}>'


def paragraph(text):
    return {'type': 'paragraph', 'text': text}


def bullets(items):
    return {'type': 'bullets', 'items': items}


def table(headers, rows):
    return {'type': 'table', 'headers': headers, 'rows': rows}


def section(key, title, *blocks):
    return {'id': key, 'title': title, 'blocks': list(blocks)}


def parents(key):
    return tuple(parent.split(':')[1] for parent in CROSSES[key]['parents'])


def produce(key):
    return CROPS[key]['harvest']['outputs'][0]['item']


# Quantities follow CropProduction.harvest. A normal crop gains one per two
# points of Gain, a small yield one per twelve points. Numbers denote constants.
NORMAL = ('1-16', '1-16')
SMALL = ('1-3', '1-3')
QUANTITIES = {
    'sticky_reed': NORMAL, 'flax': ('3-18', '1-16'), 'cyazint': NORMAL,
    'venomilia': ('1-16', '1-3'), 'terra_wart': ('2-17', '1-16'), 'milk_wart': ('1-16', '3-18'),
    'bobs_yer_uncle_ranks_berries': ('1-3', '3/6/9'), 'egg_plant': ('1', '3-18'),
    'meat_rose': ('1-16', '3-48'), 'corium': ('2-17', '1-16'), 'plumbiscus': ('1-3', '3/6/9'),
    'aurelia': ('1-3', '2/4/6'), 'withereed': NORMAL, 'tearstalks': ('2', '1-4'),
    'diareed': ('1', '1'), 'drought_flower': NORMAL, 'field_bell': NORMAL
}
for species in ('red_wheat shining oil_berries corpse_plant creeper_weed slime_plant spidernip '
                'blackthorn eating_plant filter_cotton resin_grass').split():
    QUANTITIES[species] = ('3-18', '1-16')
for species in 'cyprium stagnium ferru blazereed ender_blossom'.split():
    QUANTITIES[species] = ('2-4', '1-3')


def regrow(key, form):
    if ((form == 1 and key in {'sticky_reed', 'milk_wart', 'egg_plant', 'drought_flower', 'field_bell'})
            or (form == 2 and key in {'resin_grass', 'filter_cotton', 'terra_wart', 'cyprium', 'stagnium'})):
        return CROPS[key]['stages'] - 2
    if form == 2 and key in {'ender_blossom', 'blazereed'}:
        return 1
    return CROPS[key]['harvest']['regrow_stage']


NOTES = {
    'sticky_reed': (
        '粗秆蓄脂型成熟后，还能用§<link;mhera:treetap#overview;木龙头>或§<link;mhera:electric_treetap#overview;电动树脂提取器>取脂。产量每满 10 点多得一份，共 1 至 4 份，取完退回第 2 阶。空手采收按表中数量结算。',
        'Tap a ripe Resin tap plant with a §<link;mhera:treetap#overview;Treetap> or §<link;mhera:electric_treetap#overview;Electric Treetap>. This gives one resin plus one per 10 Gain, up to four, and leaves the stalk at stage 2. The table covers ordinary picking.'),
    'flax': (
        '要用线，选长纤维。要扩种，选多分蘖。安装农厨纪元后，两种亚麻都有自己的种子。机电纪元的亚麻收线，农厨纪元的亚麻收亚麻茎。',
        'Pick Long fiber for string or Many shoots for seed stock. With Cultivera installed, keep the two flax lines separate. Machinera flax gives string and Cultivera flax yields stalks.'),
    'resin_grass': (
        '用两份带胶纤维和一根线制作八段§<link;mhera:insulation_tape#overview;绝缘带>。需要频繁采收时选再生型。',
        'Two Resin Fibers and one string make eight pieces of §<link;mhera:insulation_tape#overview;Insulation Tape>. Choose Regrowth for frequent picking.'),
    'filter_cotton': (
        '四份滤棉絮围住一根线可合成 16 片§<link;mhera:wash_filter#overview;洗矿滤芯>。装入§<link;mhera:ore_washing_plant#overview;洗矿机>升级槽后，每批洗矿消耗一片，耗水减半。',
        'Place four tufts around one string to craft 16 §<link;mhera:wash_filter#overview;Ore Washer Filters>. Fit them in an §<link;mhera:ore_washing_plant#overview;Ore Washing Plant> upgrade slot to spend one filter per batch and cut water use in half.'),
    'oil_berries': (
        '早收型每阶只需通常生长点数的 3/4。四份油浆果可以在打粉机里打成一份生物糠。',
        'Early fruit needs three quarters of the usual growth points per stage. Macerate four Oil Berries into one Bio Chaff.'),
    'bobs_yer_uncle_ranks_berries': (
        '快熟型每阶需要通常生长点数的 2/3，厚果皮型需要两倍，每茬收三倍。浆果可送入提取机制取小撮绿宝石粉。',
        'Early needs two thirds of the normal growth points per stage. Thick skin needs twice the normal points and yields three times as many berries. Extract the berries for Tiny Piles of Emerald Dust.'),
    'blackthorn': (
        '荆棘型成熟后会拖慢穿过植株的生物，横向减速尤其明显。留在路口，采收后等它再次成熟才有效。',
        'Ripe Thorny plants slow creatures that brush against them, especially sideways. Leave one in a passage. Picking suspends the effect until it ripens again.'),
    'cyazint': (
        '交叉架上方留空。若两种颜色都想要，可保留两株不同花色的后代，分开选育。',
        'Keep the sky open above the crossing. To grow both dye colors, save one seed line of each color and select them separately.'),
    'venomilia': (
        '毒粉型的收成可配制§<link;mhera:organic_herbicide#overview;有机除草剂>。长效花粉型收获的§<link;mhera:potent_pollen#overview;长效除草花粉>可直接用在作物架上，每份可清除杂草并将除草防护补满至 200。',
        'Use the Toxic powder harvest to make §<link;mhera:organic_herbicide#overview;Organic Herbicide>. Apply §<link;mhera:potent_pollen#overview;Long-lasting Weedkiller Pollen> from the Persistent pollen form directly to a Crop Stick to clear weeds and fill weed protection to 200.'),
    'red_wheat': (
        '成熟感应型长到第 6 阶就持续发出强度 15 的红石信号。采收后信号停止，可接红石灯提醒收获。',
        'At stage 6, Ripe signal gives a steady redstone signal of 15 until picked. Wire it to a lamp to tell when the crop is ready.'),
    'shining': (
        '蓄光型要留在架上。成熟后每 80 刻检查一次光照，在露天日光下蓄光，入夜后发亮。玻璃棚会挡住蓄光所需的直射光。',
        'Leave Night light ripe on the stick. It checks light every 80 ticks, charges under open daylight and glows after dark. Even a glass roof prevents charging.'),
    'drought_flower': (
        '成熟后每 40 刻检查下方耕地所在的水平面。近距型向各边看 2 格，远距型看 4 格。范围内有湿润度为 0 的耕地时，花朵卷起并发出强度 15 的红石信号。',
        'Once ripe, the bloom checks the farmland layer every 40 ticks. It looks two blocks each way for Local regrowth and four for Wide sensor. Farmland at zero moisture makes the bloom curl and emit a redstone signal of 15.'),
    'field_bell': (
        '成熟后每 40 刻检查同层的作物架。近距型向各边看 2 格，远距型看 4 格。有杂草时，铃朝最近的一株倾斜，并发出强度 15 的红石信号。',
        'Once ripe, the bell checks Crop Sticks on its level every 40 ticks. It looks two blocks each way for Local regrowth and four for Wide watch. It points toward the nearest weed and emits a redstone signal of 15.'),
    'eating_plant': (
        '成熟的捕草型每 40 刻检查四个正方向相邻的作物架。吃掉一株杂草后退回第 1 阶。想靠它除草，就别让作物收割机抢先摘掉。',
        'A ripe Weed trap checks the four adjacent Crop Sticks every 40 ticks. It eats one weed and returns to stage 1. Keep it out of the Crop Harvester\'s reach if it is guarding the field.'),
    'egg_plant': (
        '错峰开花型每次固定给一个鸡蛋，只要再长一阶就能收。齐花型每茬从头长，适合一次收一批。',
        'Staggered gives exactly one egg and needs one more stage to flower again. Full bloom starts over after picking and gives a larger batch.'),
    'corpse_plant': (
        '耐阴型即使在完全黑暗中也能生长。丰产型仍要补光。可以先在明暗交界处育种，再把耐阴后代移入地窖。',
        'Shade tolerant grows even in complete darkness. Abundant still needs light. Cross the parents at the edge of the shade, then transplant the shade-tolerant line into a cellar.'),
    'meat_rose': (
        '薄瓣型每阶只需通常生长点数的 2/3。厚瓣型需要两倍，收成按普通数量的三倍计算，最多 48 块生猪排。',
        'Thin petals needs two thirds of the usual growth points per stage. Thick petals needs twice the usual points and triples the normal harvest, up to 48 raw porkchops.'),
    'corium': (
        '表中为无支架的收成。紧贴植株上方竖放 1 至 3 格栅栏或铁栏杆，两型采收后都退回第 2 阶。此时丛生型收 2 至 4 张皮革，攀缘型收 1 至 3 张再加支架高度。攀缘型在第 2 阶也可空手剥一张，剥后退回第 1 阶。',
        'The table assumes no support. Stack one to three fences or iron bars directly above the plant. Both forms then regrow from stage 2. Bushy yields 2 to 4 leather and Climbing yields 1 to 3 plus the support height. At stage 2, pick a supported Climbing plant by hand for one leather and leave it at stage 1.'),
    'spidernip': (
        '吐丝型成熟后会像蛛网一样拖慢穿过的生物。两种花都收蜘蛛眼。需要线时请种机电纪元的亚麻。',
        'A ripe Webbing plant slows creatures like a cobweb. Both forms give spider eyes. For string, grow Machinera flax.'),
    'slime_plant': (
        '缓冲型成熟后会清零接触者的坠落距离，并把快速下落降至每刻 0.12 格。采过的植株要再次成熟才有缓冲效果。',
        'A ripe Cushion resets fall distance on contact and slows a fast descent to 0.12 blocks per tick. After picking, wait for it to ripen before relying on the effect again.'),
    'creeper_weed': (
        '成熟的警戒型每 10 刻探测一次苦力怕，范围覆盖水平各 6 格与上下各 3 格。范围内有存活的苦力怕时，植株发出强度 15 的红石信号。',
        'A ripe Alarm checks for creepers every 10 ticks. It covers six blocks each way horizontally and three above and below. A living creeper in range triggers a redstone signal of 15.'),
    'aurelia': (
        '晴日结穗型最后一阶还要晴天和露天日照。把它种在屋外，顶上连玻璃也不要放。温室里更适合四时结穗型。',
        'Sunny harvest needs clear weather and direct daylight for the final stage. Leave the sky open, even above a glasshouse. Grow All weather indoors.'),
    'blazereed': (
        '保留耕地下的岩浆块，或在植株同层紧挨着的四个正方向之一放熔岩、火或岩浆块，两型每阶所需的生长点数都会减半。',
        'A magma block below the farmland halves growth requirements for both forms. Adjacent lava, fire or magma at plant height on any cardinal side has the same effect.'),
    'plumbiscus': (
        '嫩叶型每阶只需通常生长点数的 2/3。厚叶型需要两倍，单次收三倍铅粉。',
        'Young leaf needs two thirds of the usual growth points per stage. Thick leaf needs twice the normal points and yields three times the dust.'),
    'ender_blossom': (
        '在相邻架上并排种两株，两株每阶所需生长点数都减半。旁边已有成熟末影花时，只差最后一阶且光照充足的花苞可在下次生长时直接成熟。',
        'Plant two side by side to halve growth requirements for both. If one is ripe, a well-lit neighbor one stage from maturity can finish on its next growth check.'),
    'tearstalks': (
        '蓄泪型成熟时先有一滴。继续留株，每过 8 次随机生长刻再蓄一滴，最多四滴。作物收割机会等蓄满再收，手采可以提前。',
        'Pooled tears starts with one drop when ripe. Leave it in place for one extra drop every eight random growth ticks, up to four. The Crop Harvester waits for all four. You can pick earlier by hand.'),
    'diareed': (
        '粉末型每阶需要通常生长点数的 3 倍，完整结晶型需要 24 倍。完整结晶型的架内水分和养分都要大于 0，任一耗尽就暂停生长。产量性状再高，每茬也只收一份。',
        'Powder needs three times the usual growth points per stage. Whole crystal needs 24 times as many as a normal crop and stops whenever the stick runs out of water or nutrients. Both forms yield one item per harvest regardless of Gain.'),
    'terra_wart': (
        '大块茎型每阶只需通常生长点数的 3/4。大地疣可直接播回空架，要保留选好的性状，应用剪刀留种后再种下种子袋。',
        'Large tubers needs three quarters of the usual growth points per stage. You can plant a harvested Terra Wart directly. To keep selected traits, use shears and replant the seed bag.'),
}


class Reference:
    def __init__(self, locale):
        self.zh = locale == 'zh_cn'
        self.lang = read(ASSETS / 'lang' / (locale + '.json'))
        self.separator = self.tr('、', ', ')

    def tr(self, zh, en):
        return zh if self.zh else en

    def item(self, item):
        namespace, path = item.split(':')
        if namespace == 'mhera':
            for kind in ('item', 'block'):
                key = f'{kind}.mhera.{path}'
                if key in self.lang:
                    return self.lang[key]
            raise KeyError(item)
        return self.tr(VANILLA[path], VANILLA_EN.get(path, path.replace('_', ' ').title()))

    def name(self, key):
        label = self.lang[CROPS[key]['name_key']]
        if key == 'shining':
            return label
        return label.removesuffix(self.tr('作物', ' Crop'))

    def target(self, key, anchor='overview'):
        if key in FOUNDING:
            return link('crop_founders', self.name(key), FOUNDING[key])
        return link('crop_' + key, self.name(key), anchor)

    def title(self, key):
        return self.tr(GROUPS[key][0], GROUPS[key][1])

    def entry(self, key, group, order, title, summary, icon, tags, bindings, sections):
        return dict(id='crop_' + key, category='crop_' + group, order=order, title=title,
                    summary=summary, icon=icon, tags=list(dict.fromkeys(tags)),
                    item_bindings=bindings, sections=sections)

    def outputs(self, key):
        base = produce(key)
        first = 'mhera:small_diamond_dust' if key == 'diareed' else base
        return first, OTHER_OUTPUTS.get(key, base)

    def yields(self, key):
        return self.tr('或', ' or ').join(dict.fromkeys(map(self.item, self.outputs(key))))

    def join_links(self, items, zh_pair='与'):
        if len(items) == 1:
            return items[0]
        if self.zh:
            if len(items) == 2:
                return items[0] + zh_pair + items[1]
            return '  ·  '.join(items)
        if len(items) == 2:
            return f'{items[0]} and {items[1]}'
        return ', '.join(items[:-1]) + ', and ' + items[-1]

    def condition(self, key):
        block = CROSSES[key]['condition']
        if block == 'mhera:daylight':
            return self.tr('交叉架上方完全露天，扣除天色影响后的天空光照至少为 12。玻璃也会遮挡直射光。',
                           'Leave the sky open directly above the crossing. Sky light after dimming must reach 12. Even glass blocks direct sun.')
        if block == 'mhera:leaves':
            return self.tr('在交叉架正上方放树叶，可以贴着架子，也可以隔一格空气。',
                           'Put leaves immediately above the crossing or leave one air block between the leaves and the stick.')
        material = self.item(block)
        text = self.tr(f'把{material}放在中间耕地正下方，距离交叉架两格。',
                       f'Place {material} directly under the middle farmland block, two blocks below the crossing.')
        if key == 'blazereed':
            text += self.tr('双亲成熟后，用一份烈焰粉右击空交叉架。每次出苗都要重新加粉。',
                            ' Once both parents are ripe, use one blaze powder on the empty crossing. Repeat for each new seedling.')
        return text

    def cross(self, key):
        tr = self.tr
        left, right = (self.target(p) for p in parents(key))
        layout = tr(f'并排放三座架子。左边种{left}，中间留空交叉架，右边种{right}。等双亲都成熟。',
                    f'Plant {left} and {right} on either side of an empty crossing. Let both parents ripen.')
        blocks = [paragraph(layout), paragraph(self.condition(key))]
        if any(p.endswith('_mushroom') for p in parents(key)):
            blocks.append(paragraph(tr('把亲本处的亮度控制在 9 至 12，两株都能生长。',
                                       'Keep both parents at light level 9 to 12 so the mushroom and its partner can both grow.')))
        peers = [self.target(k, 'cross') for k in CROSSES
                 if k != key and set(parents(k)) == set(parents(key))]
        if peers:
            alternatives = self.join_links(peers, '或')
            blocks.append(paragraph(tr(f'保留双亲，移出幼苗。换个环境还可育出 {alternatives}。' if len(peers) >= 3
                                       else f'保留双亲，移出幼苗。换个环境还可育出{alternatives}。',
                                       f'Lift the seedling and keep the parents. Other conditions give {alternatives}.')))
        return section('cross', tr('亲本与交叉架摆法', 'Parents and crossing layout'), *blocks)

    def production(self, key, forms):
        tr = self.tr
        growth = CROPS[key]['growth']
        age = CROPS[key]['stages'] - 1
        light = tr('亮度至少为 9。', 'Provide light level 9 or higher. ')
        if key == 'corpse_plant':
            light = tr('丰产型要求亮度至少为 9。', 'Abundant needs light level 9 or higher. ')
        if 'support' in growth:
            when = tr('每一阶', 'at every stage') if key == 'diareed' else tr('最后一阶', 'for the final stage')
            support = self.item(growth['support'])
            tag = growth['support_tag']
            light += tr(f'{when}都要在耕地下保留{support}，带 {tag} 标签的方块也能支撑生长。' if key == 'diareed'
                        else f'长到最后一阶前，要在耕地下放{support}。带 {tag} 标签的方块也能支撑生长。',
                        f'Keep {support} under the farmland {when}. Blocks tagged {tag} also support growth.')
        else:
            light += tr('移栽后可用普通耕地，不必重现杂交环境。',
                        'After transplanting, ordinary farmland works without the crossing setup.')
        rows = [[form, self.item(item) + ' × ' + quantity, str(regrow(key, i))]
                for i, (form, item, quantity) in enumerate(zip(forms, self.outputs(key), QUANTITIES[key]), 1)]
        blocks = [paragraph(light), table(tr(['专属性状', '成熟采收', '退回阶段'],
                                             ['Specialization', 'Ripe harvest', 'Regrows from']), rows)]
        if key in NOTES:
            blocks.append(paragraph(tr(*NOTES[key])))
        small = {'venomilia', 'corium', 'aurelia', 'blazereed', 'plumbiscus', 'ender_blossom',
                 'bobs_yer_uncle_ranks_berries', 'cyprium', 'stagnium', 'ferru'}
        if key in small:
            limit = tr('长效花粉型', 'Persistent pollen') if key == 'venomilia' else (
                tr('有支架时', 'Supported plants') if key == 'corium' else tr('两型', 'Both forms'))
            verb = 'uses' if key == 'venomilia' else 'use'
            blocks.append(paragraph(tr(f'{limit}的收成分三档。产量 0 至 11 取最低档，12 至 23 取中档，24 至 31 取最高档。',
                                       f'{limit} {verb} three yield bands: Gain 0 to 11 gives the low count, 12 to 23 the middle count, and 24 to 31 the high count.')))
        form = CROPS[key]['harvest'].get('seed_form')
        if form:
            name = forms[form - 1]
            blocks.append(paragraph(tr(f'品系稳定后，在制种田由作物收割机采收，{name}型每次出四袋，另一型出两袋。',
                                       f'After stabilization, the Crop Harvester collects four bags from a {name} seed plant and two from the other form.')))
        return section('production', tr(f'移栽与收获 · 第 {age} 阶成熟', f'Growing and picking · ripe at stage {age}'), *blocks)

    def page(self, key, group, order):
        tr = self.tr
        title = self.name(key)
        forms = [self.lang[f'crop.mhera.{key}.form.{n}'] for n in (1, 2)]
        outputs = self.yields(key)
        summary = tr(f'收获{outputs}。比较{forms[0]}与{forms[1]}的用途，查阅移栽要求。',
                     f'Harvest {outputs}. Compare {forms[0]} and {forms[1]} and check growing conditions.')
        verb = 'have' if title.endswith(('Berries', 'Tearstalks')) else 'has'
        intro = tr(f'{title}有两种专属性状。想选定一种，可先保留两株{title}做同种选育。',
                   f'{title} {verb} two specializations. Keep two plants of this species to select the one you want.')
        plan = link('crop_selection', tr('同种选育', 'Selecting a line'))
        bag = link('crop_seed_bag', tr('留种与移苗', 'Saving seed'))
        rates = link('crop_selection', tr('产量算法', 'Yield rules'), 'yield')
        cross = link('crop_stick', tr('交叉架', 'Setting up a crossing'))
        overview = section('overview', tr('选育方向', 'Choosing a line'), paragraph(intro),
                           paragraph('  ·  '.join([cross, bag, plan, rates])))
        links = []
        children = [self.target(k, 'cross') for k in CROSSES if key in parents(k)]
        if children:
            names = self.join_links(children, '与')
            links.append(tr(f'用作亲本可培育 {names}。' if len(children) >= 3 else f'用作亲本可培育{names}。',
                            f'Use this parent to breed {names}.'))
        for product in dict.fromkeys(self.outputs(key)):
            if product.startswith('mhera:'):
                item = product.split(':')[1]
                links.append(link(PRODUCT_LINKS.get(item, item), self.item(product)))
        links.extend([link('crop_reference', self.title(group), group),
                      link('crop_breeding', tr('作物育种入门', 'Crop breeding guide'))])
        navigation = section('related', tr('相关查阅', 'Related pages'), bullets(links))
        tags = [title, self.lang[CROPS[key]['name_key']], *forms, *map(self.item, self.outputs(key)),
                tr('杂交', 'crossbreeding'), key]
        return self.entry(key, group, order, title, summary, produce(key), tags,
                          [f'mhera:{key}_crop'] if key in NAMED else [],
                          [overview, self.cross(key), self.production(key, forms), navigation])

    def index(self):
        tr = self.tr
        sections = [section('overview', tr('按收获物找品种', 'Find a crop by its harvest'),
                            paragraph(tr('这里收录 33 种杂交作物。点品种名可直接查到双亲、环境和两种专属性状。想自己试种，可先看§<link;mhera:crop_breeding#overview;入门指南>。',
                                         'This reference covers 33 hybrids. Select a name to see the exact crossing conditions, parents and both specializations. For hints only, start with the §<link;mhera:crop_breeding#overview;breeding guide>.')),
                            paragraph('  ·  '.join(link('crop_reference', self.title(g), g) for g in GROUPS)))]
        for group, (_, _, _, keys) in GROUPS.items():
            rows = [self.target(key, 'cross') + '  ·  ' + self.yields(key) for key in keys.split()]
            sections.append(section(group, self.title(group), bullets(rows)))
        return self.entry('reference', 'farming', 30, tr('杂交品种查阅', 'Hybrid reference'),
                          tr('按收获物查找 33 种作物。各品种页列出确切的亲本和环境条件。',
                             'Look up 33 hybrids by harvest. Each species page reveals its parents and the exact setup.'),
                          'mhera:cropnalyzer', tr(['查阅', '杂交表', '亲本', '杂交配方'], ['hybrids', 'parents', 'crosses']), [], sections)

    def founders(self):
        tr = self.tr
        sections = [section('overview', tr('直接播种', 'Planting directly'),
                            paragraph(tr('这 20 种基础作物都能用原版物品在空§<link;mhera:crop_stick#overview;作物架>上播种。每次用一个，初株没有选定专属性状。想让它们繁育，另留一个空交叉架。',
                                         'Plant any of these 20 crops on an empty §<link;mhera:crop_stick#overview;Crop Stick> with one vanilla item. The first plant has no specialization. Leave a separate crossing empty for breeding.')),
                            paragraph(tr('同种选育后，早熟型每阶只需通常生长点数的 3/4，丰产型每茬多收一份。用§<link;mhera:crop_seed_bag#overview;种子袋>保留所选性状。大地疣也能直接播回，但最初需要杂交。',
                                         'After selection, Early needs three quarters of the usual growth points per stage. Productive gives one extra item. Preserve the traits in a §<link;mhera:crop_seed_bag#overview;seed bag>. Terra Wart can also be replanted once you have bred it.')),
                            paragraph('  ·  '.join(link('crop_founders', tr(zh, en), g) for g, (zh, en, _) in FOUNDERS.items())))]
        for group, (zh, en, keys) in FOUNDERS.items():
            rows = []
            for key in keys.split():
                crop = CROPS[key]
                seed = self.item(crop['seeds'][0])
                if key == 'tulip':
                    seed = tr('四种原版郁金香（橙色/红色/白色/粉红色）', 'Orange, red, white, or pink tulip')
                rows.append([seed, self.item(produce(key)), f"{crop['stages'] - 1} → {crop['harvest']['regrow_stage']}"])
            blocks = [table(tr(['播种材料', '采收物', '成熟 → 再生'], ['Plant', 'Harvest', 'Ripe → regrowth']), rows)]
            if group == 'fungi':
                blocks.append(paragraph(tr('红蘑菇和棕蘑菇需要亮度 0 至 12。与其他作物一起种时，保持亮度 9 至 12。下界疣在作物架上也要光照。',
                                           'Both mushrooms grow at light levels 0 to 12. Use 9 to 12 when sharing a plot with other crops. Nether wart also needs light on a Crop Stick.')))
            sections.append(section(group, tr(zh, en), *blocks))
        sections.append(section('next', tr('下一步', 'Next steps'), paragraph('  ·  '.join([
            link('crop_breeding', tr('开始育种', 'Start breeding')), link('crop_selection', tr('同种选育', 'Selection')),
            link('crop_reference', tr('查阅杂交品种', 'Hybrid reference'))]))))
        return self.entry('founders', 'guide', 20, tr('基础种源', 'Starter crops'),
                          tr('查看 20 种基础作物的播种材料、收获物和成熟阶段。',
                             'Planting items, harvests and maturity stages for 20 starter crops.'),
                          'minecraft:wheat_seeds', [tr('播种', 'planting'), *map(self.name, FOUNDING)],
                          [f'mhera:{k}_crop' for k in FOUNDING], sections)


def generated():
    categories = [('farming', '作物育种', 'Crop breeding', 'mhera:crop_stick'),
                  ('guide', '育种与农田管理', 'Breeding and field care', 'mhera:cropnalyzer')]
    categories.extend((group, zh, en, icon) for group, (zh, en, icon, _) in GROUPS.items())
    for i, (key, zh, en, icon) in enumerate(categories):
        yield WIKI / 'categories' / f'crop_{key}.json', dict(
            id='crop_' + key, parent='crop_farming' if i else '', order=10 * i if i else 85,
            icon=icon, title=dict(zh_cn=zh, en_us=en))
    for locale in LANGUAGES:
        ref = Reference(locale)
        entries = WIKI / 'entries' / locale
        yield entries / 'crop_reference.json', ref.index()
        yield entries / 'crop_founders.json', ref.founders()
        for group, (_, _, _, keys) in GROUPS.items():
            for i, key in enumerate(keys.split(), 1):
                yield entries / f'crop_{key}.json', ref.page(key, group, i * 10)


def dump(value):
    return json.dumps(value, ensure_ascii=False, indent=2) + '\n'


GUIDES = ('breeding', 'stick', 'seed_bag', 'selection', 'care', 'automation', 'flavor', 'troubleshooting')


def verify():
    """Check references, registration, discovery boundaries and both translations."""
    keys = [key for *_, names in GROUPS.values() for key in names.split()]
    if len(keys) != len(set(keys)) or set(keys) != set(CROSSES) or set(keys) != set(QUANTITIES):
        raise ValueError('Every hybrid needs one reference page and both harvest quantities')
    starters = {k for k, d in CROPS.items() if d.get('seeds') and 'cross' not in d}
    if set(FOUNDING) != starters or not NAMED <= set(CROPS):
        raise ValueError('Check starter crops and block identities')
    categories = {p.stem: read(p) for p in (WIKI / 'categories').glob('*.json')}
    pages = {'crop_' + key for key in (*keys, *GUIDES, 'founders', 'reference')}
    pages.update(('cropnalyzer', 'weed', 'crop_harvester', 'cropmatron', 'seed_sorter', 'seed_producer'))
    bindings = {'mhera:crop_stick': 'crop_stick', 'mhera:crop_seed_bag': 'crop_seed_bag',
                'mhera:crop_carrier': 'crop_breeding', 'mhera:weed_crop': 'weed'}
    for k in NAMED - {'weed'}:
        bindings[f'mhera:{k}_crop'] = 'crop_founders' if k in FOUNDING else 'crop_' + k
    signatures = {}
    for locale in LANGUAGES:
        entries = {p.stem: read(p) for p in (WIKI / 'entries' / locale).glob('*.json')}
        for binding, target in bindings.items():
            owners = [k for k, e in entries.items() if binding in e.get('item_bindings', [])]
            if owners != [target]:
                raise ValueError(f'{locale} {binding} should resolve only to {target}, got {owners}')
        for k in pages:
            page = entries[k]
            category = categories[page['category']]
            if category['parent'] and category['parent'] not in categories:
                raise ValueError(f'Orphan category {category["id"]}')
            ids = [s['id'] for s in page['sections']]
            signature = (ids, page['category'], page['order'], page['icon'], page.get('item_bindings'))
            if (page['id'] != k or ids[0] != 'overview' or len(ids) != len(set(ids))
                    or signatures.setdefault(k, signature) != signature):
                raise ValueError(f'Check section IDs and bilingual metadata: {locale}/{k}')
            if 'cvera:' in dump(page):
                raise ValueError(f'Optional mod dependency in {k}')
            for section_data in page['sections']:
                for block in section_data['blocks']:
                    if block['type'] == 'table' and any(
                            len(row) != len(block['headers']) for row in block['rows']):
                        raise ValueError(f'Malformed table in {locale}/{k}')
        for k, entry in entries.items():
            for target, anchor in re.findall('§<link;mhera:([^#;]+)#([^;]+);', dump(entry)):
                if k not in pages and target not in pages:
                    continue
                if target not in entries or anchor not in {s['id'] for s in entries[target]['sections']}:
                    raise ValueError(f'Broken link from {locale}/{k} to {target}#{anchor}')
        reference = dump(entries['crop_reference'])
        ref = Reference(locale)
        for k in CROSSES:
            page = entries['crop_' + k]
            cross = dump(next(s for s in page['sections'] if s['id'] == 'cross'))
            if ref.target(k, 'cross') not in reference or not all(ref.target(p) in cross for p in parents(k)):
                raise ValueError(f'Missing parent or index link for {locale}/{k}')
            if ref.condition(k) in page['summary'] or '§<' in page['summary']:
                raise ValueError(f'Crossing solution in summary: {locale}/{k}')
        for k in ('crop_breeding', 'crop_stick', 'crop_seed_bag'):
            if any(f'mhera:crop_{hybrid}#' in dump(entries[k]) for hybrid in keys):
                raise ValueError(f'Guide should offer hints before solutions: {locale}/{k}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='fail on stale files without writing')
    check = parser.parse_args().check
    files = {path: dump(value) for path, value in generated()}
    registry = ROOT / 'assets/SOURCES.md'
    lines = registry.read_text(encoding='utf-8')
    paths = set(files)
    paths.update(WIKI / 'entries' / locale / f'crop_{guide}.json'
                 for locale in LANGUAGES for guide in GUIDES)
    for path in sorted(paths):
        relative = path.relative_to(ROOT).as_posix()
        if f'| `{relative}` | new |' not in lines:
            lines += f'| `{relative}` | new | Machinera 项目 | LGPL-3.0-only | 作物育种百科 | 2026-12-28 |\n'
    files[registry] = lines
    stale = [p for p, value in files.items() if not p.exists() or p.read_text(encoding='utf-8') != value]
    if check and stale:
        raise SystemExit('Run tools/generate_crop_wiki.py to update ' + ', '.join(p.name for p in stale))
    for path in stale:
        path.write_text(files[path], encoding='utf-8')
    if check:
        verify()
    print(f'Crop wiki: {len(CROSSES)} hybrids, {len(FOUNDING)} founders, {len(stale)} updated files.')


if __name__ == '__main__':
    main()
