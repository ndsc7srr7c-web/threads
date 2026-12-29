"""아이폰 단축어 "말로 AI"를 만드는 코드.

말하기 → 글자로 바뀜 → 보낼 앱 고르기 → 그 앱의 입력창에 글이 들어간 채로 열림.
애플 기본 동작만 씁니다. 인터넷으로 글을 따로 보내는 동작은 없습니다.
"""
import plistlib
import sys
import uuid

TEXT = "보낼 글"          # 단축어 안에서 쓰는 변수 이름
OBJ = "\ufffc"           # 단축어가 글 속에서 변수 자리를 표시하는 글자

# 메뉴에 보이는 이름, 글을 받는 주소. 순서를 바꾸거나 줄을 지우면 메뉴도 그대로 바뀝니다.
LINKS = [
    ("ChatGPT", "https://chatgpt.com/?q="),
    ("Claude", "https://claude.ai/new?q="),
    ("Perplexity (바로 검색)", "https://www.perplexity.ai/search?q="),
]
GEMINI = "Gemini (열리면 붙여넣기)"
SHARE = "다른 앱으로 보내기…"
CLIP = "＋ 복사해 둔 글도 함께"


def new_id():
    return str(uuid.uuid4()).upper()


def variable(name):
    return {"Type": "Variable", "VariableName": name}


def result(of, name):
    return {"Type": "ActionOutput", "OutputUUID": of, "OutputName": name}


def token(value):
    """동작의 입력 칸 하나에 변수를 통째로 넣을 때."""
    return {"Value": value, "WFSerializationType": "WFTextTokenAttachment"}


def text(*parts):
    """글자와 변수를 섞은 글."""
    string, spots = "", {}
    for p in parts:
        if isinstance(p, str):
            string += p
        else:
            spots["{%d, 1}" % (len(string.encode("utf-16-le")) // 2)] = p
            string += OBJ
    return {"Value": {"string": string, "attachmentsByRange": spots}, "WFSerializationType": "WFTextTokenString"}


def do(name, **params):
    return {"WFWorkflowActionIdentifier": "is.workflow.actions." + name, "WFWorkflowActionParameters": params}


def open_link(address, encoded):
    return do("openurl", **{"WFInput": text(address, result(encoded, "URL Encoded Text")), "Show-WFInput": True})


def build():
    said, encoded, clip, joined, loop, menu = (new_id() for _ in range(6))
    copy = do("setclipboard", WFInput=token(variable(TEXT)))
    stop = do("exit")

    cases = [(name, [copy, open_link(address, encoded), stop]) for name, address in LINKS]
    cases.insert(2, (GEMINI, [copy, do("openapp", WFAppIdentifier="com.google.gemini", WFSelectedApp={
        "BundleIdentifier": "com.google.gemini", "Name": "Gemini"}), stop]))
    cases.append((SHARE, [copy, do("share", WFInput=token(variable(TEXT))), stop]))
    # 복사해 둔 글을 뒤에 붙이고, 반복 동작이 메뉴를 다시 보여 줍니다.
    cases.append((CLIP, [
        do("getclipboard", UUID=clip),
        do("gettext", UUID=joined, WFTextActionText=text(variable(TEXT), "\n\n", result(clip, "Clipboard"))),
        do("setvariable", WFVariableName=TEXT, WFInput=token(result(joined, "Text"))),
    ]))

    actions = [
        do("comment", WFCommentActionText="말하면 글자로 바꿔, 고른 앱의 입력창에 넣어 줍니다. 보내기는 그 앱에서 직접 누르세요."),
        do("dictatetext", UUID=said, WFSpeechLanguage="ko-KR", WFDictateTextStopListening="On Tap"),
        do("setvariable", WFVariableName=TEXT, WFInput=token(result(said, "Dictated Text"))),
        do("repeat.count", GroupingIdentifier=loop, WFControlFlowMode=0, WFRepeatCount=3),
        do("urlencode", UUID=encoded, WFEncodeMode="Encode", WFInput=text(variable(TEXT))),
        do("choosefrommenu", GroupingIdentifier=menu, WFControlFlowMode=0,
           WFMenuPrompt=text(variable(TEXT)), WFMenuItems=[name for name, _ in cases]),
    ]
    for name, steps in cases:
        actions.append(do("choosefrommenu", GroupingIdentifier=menu, WFControlFlowMode=1, WFMenuItemTitle=name))
        actions += steps
    actions += [
        do("choosefrommenu", GroupingIdentifier=menu, WFControlFlowMode=2, UUID=new_id()),
        do("repeat.count", GroupingIdentifier=loop, WFControlFlowMode=2, UUID=new_id()),
    ]
    return {
        "WFWorkflowMinimumClientVersionString": "900",
        "WFWorkflowMinimumClientVersion": 900,
        "WFWorkflowClientVersion": "2302.0.5",
        "WFWorkflowIcon": {"WFWorkflowIconStartColor": 2071128575, "WFWorkflowIconGlyphNumber": 59780},
        "WFWorkflowActions": actions,
        "WFWorkflowInputContentItemClasses": ["WFStringContentItem"],
        "WFWorkflowOutputContentItemClasses": [],
        "WFWorkflowHasOutputFallback": False,
        "WFWorkflowHasShortcutInputVariables": False,
        "WFWorkflowImportQuestions": [],
        "WFQuickActionSurfaces": [],
        "WFWorkflowTypes": [],
    }


if __name__ == "__main__":
    with open(sys.argv[1], "wb") as f:
        plistlib.dump(build(), f, fmt=plistlib.FMT_BINARY, sort_keys=False)
