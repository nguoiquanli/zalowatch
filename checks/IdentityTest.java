package cv.nguoiquanli.zalowatch;

public class IdentityTest {
    private static void check(boolean condition) {
        if(!condition) throw new AssertionError();
    }
    public static void main(String[] args) {
        check(Identity.matches(8,17,"17","An","8-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"18","An","8-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",100,false,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","80-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",11000,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",100,true,"tel:12345"));
        check(!Identity.matches(8,17,"17","An","8-10900","Chi",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","Group Call","8-10900","Group Call",100,true,"Zalo:Call"));
        check(Identity.number("84912345678","84912345678")==null);
        for(String invalid:new String[]{"","******123","*123#","00000000","12345678","1;2345678","0901112222,1"})
            check(Identity.number(invalid,"17")==null);
        check("+12025550147".equals(Identity.number("+1 202-555-0147","17")));
        check("+84912345678".equals(Identity.number("84912345678","17")));
        check("0912345678".equals(Identity.number("0912 345 678","17")));
        check(Identity.label("",true,true)==null);
        check("An".equals(Identity.label("An",true,true)));
        check("An".equals(Identity.label("An",false,false)));
        check("An · Zalo".equals(Identity.label("An",true,false)));
        System.out.println("Identity checks passed");
    }
}
