import * as React from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { groupsApi } from "../../api/groups";
import type { GroupResponse } from "../../types";
import { Sidebar } from "../../components/layout/Sidebar";
import { OverviewTab } from "./OverviewTab";
import { ExpensesTab } from "./ExpensesTab";
import { SettleTab } from "./SettleTab";
import { SettlementsTab } from "./SettlementsTab";
import { CreateGroupModal } from "../../components/groups/CreateGroupModal";
import { JoinGroupModal } from "../../components/groups/JoinGroupModal";
import { Button } from "../../components/ui/Button";
import { Copy, Menu, Plus } from "lucide-react";
import { Toast } from "../../components/ui/Toast";

type Tab = "overview" | "expenses" | "settle" | "settlements";

const Dashboard: React.FC = () => {
  const navigate = useNavigate();
  const { logout, user } = useAuth();
  const [groups, setGroups] = React.useState<GroupResponse[]>([]);
  const [activeGroup, setActiveGroup] = React.useState<GroupResponse | null>(
    null,
  );
  const [activeTab, setActiveTab] = React.useState<Tab>("overview");
  const [createGroupOpen, setCreateGroupOpen] = React.useState(false);
  const [joinGroupOpen, setJoinGroupOpen] = React.useState(false);
  const [isSidebarOpen, setIsSidebarOpen] = React.useState(() =>
    typeof window !== "undefined" &&
    window.matchMedia("(min-width: 768px)").matches,
  );
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);
  const [loading, setLoading] = React.useState(false);

  React.useEffect(() => {
    const desktopQuery = window.matchMedia("(min-width: 768px)");
    const syncSidebarWithViewport = (event: MediaQueryListEvent) => {
      setIsSidebarOpen(event.matches);
    };

    desktopQuery.addEventListener("change", syncSidebarWithViewport);
    return () =>
      desktopQuery.removeEventListener("change", syncSidebarWithViewport);
  }, []);

  const loadGroups = async () => {
    setLoading(true);
    try {
      const data = await groupsApi.list();
      setGroups(data);
      if (data.length > 0 && !activeGroup) {
        setActiveGroup(data[0]);
      }
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to load groups",
        type: "error",
      });
    } finally {
      setLoading(false);
    }
  };

  React.useEffect(() => {
    loadGroups();
  }, []);

  const handleCreateGroup = async (data: {
    name: string;
    description?: string;
  }) => {
    try {
      const newGroup = await groupsApi.create(data);
      setGroups((prev) => [...prev, newGroup]);
      setActiveGroup(newGroup);
      setCreateGroupOpen(false);
      setToast({ message: "Group created successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to create group",
        type: "error",
      });
    }
  };

  const handleJoinGroup = async (data: { inviteCode: string }) => {
    try {
      const joinedGroup = await groupsApi.join(data);
      setGroups((prev) => [...prev, joinedGroup]);
      setActiveGroup(joinedGroup);
      setJoinGroupOpen(false);
      setToast({ message: "Joined group successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to join group",
        type: "error",
      });
    }
  };

  const copyInviteCode = async (code: string) => {
    await navigator.clipboard.writeText(code);
    setToast({ message: "Invite code copied to clipboard!", type: "success" });
  };

  if (loading || !user) return null;

  return (
    <div className="flex h-screen bg-canvas">
      {isSidebarOpen && (
        <button
          type="button"
          aria-label="Close sidebar"
          onClick={() => setIsSidebarOpen(false)}
          className="fixed inset-0 z-30 bg-slate-900/30 md:hidden"
        />
      )}
      <Sidebar
        groups={groups.map((g) => ({
          id: g.id,
          name: g.name,
          memberCount: g.memberCount,
          userRole: g.userRole,
          inviteCode: g.inviteCode,
        }))}
        activeGroupId={activeGroup?.id || null}
        onSelectGroup={(id) => {
          const group = groups.find((g) => g.id === id);
          setActiveGroup(group || null);
          setActiveTab("overview");
        }}
        onCreateGroup={() => setCreateGroupOpen(true)}
        onJoinGroup={() => setJoinGroupOpen(true)}
        onLogout={() => logout()}
        isOpen={isSidebarOpen}
        onClose={() => setIsSidebarOpen(false)}
      />

      <div
        className={`relative z-20 flex flex-1 flex-col overflow-hidden transition-[margin] duration-300 ease-in-out ${
          isSidebarOpen ? "md:ml-64" : "md:ml-0"
        }`}
      >
        <header className="z-20 flex min-h-16 flex-col gap-2 border-b border-border bg-surface px-4 py-3 md:h-16 md:flex-row md:items-center md:justify-between md:px-6 md:py-0">
          <div className="flex min-w-0 items-center gap-2 sm:gap-4">
            <button
              type="button"
              onClick={() => setIsSidebarOpen((open) => !open)}
              aria-controls="dashboard-sidebar"
              aria-label={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
              aria-expanded={isSidebarOpen}
              title={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
              className="flex h-9 w-9 items-center justify-center rounded-md text-muted transition-colors hover:bg-slate-100 hover:text-brand"
            >
              <Menu size={20} />
            </button>
            {activeGroup && (
              <button
                type="button"
                onClick={() => navigate("/login")}
                className="text-muted transition-colors hover:text-brand"
              >
                ← Back
              </button>
            )}
            <h1 className="truncate text-base font-bold text-brand sm:text-lg">
              {activeGroup?.name || "Select a group"}
            </h1>
            {activeGroup && (
              <div className="ml-2 flex shrink-0 items-center gap-2 sm:ml-4">
                <span className="text-xs font-medium uppercase tracking-wider text-muted">
                  {activeGroup.userRole}
                </span>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => copyInviteCode(activeGroup.inviteCode)}
                >
                  <Copy size={14} /> {activeGroup.inviteCode}
                </Button>
              </div>
            )}
          </div>
          {activeGroup && (
            <div className="flex max-w-full items-center gap-2 overflow-x-auto pb-1 md:pb-0">
              <Button
                variant={activeTab === "overview" ? "default" : "outline"}
                size="sm"
                aria-pressed={activeTab === "overview"}
                onClick={() => setActiveTab("overview")}
              >
                Overview
              </Button>
              <Button
                variant={activeTab === "expenses" ? "default" : "outline"}
                size="sm"
                aria-pressed={activeTab === "expenses"}
                onClick={() => setActiveTab("expenses")}
              >
                Expenses
              </Button>
              <Button
                variant={activeTab === "settle" ? "default" : "outline"}
                size="sm"
                aria-pressed={activeTab === "settle"}
                onClick={() => setActiveTab("settle")}
              >
                Smart Settle
              </Button>
              <Button
                variant={activeTab === "settlements" ? "default" : "outline"}
                size="sm"
                aria-pressed={activeTab === "settlements"}
                onClick={() => setActiveTab("settlements")}
              >
                Settlements
              </Button>
            </div>
          )}
        </header>

        <main className="flex-1 overflow-y-auto bg-canvas p-6">
          {toast && (
            <Toast
              message={toast.message}
              type={toast.type}
              onClose={() => setToast(null)}
            />
          )}
          {!activeGroup ? (
            <div className="flex h-full min-h-64 flex-col items-center justify-center gap-3 rounded-2xl border border-border bg-surface p-8 text-center shadow-card">
              <h2 className="text-xl font-semibold text-brand">
                Select a group to get started
              </h2>
              <p className="text-sm text-muted">
                Create a group to start sharing expenses.
              </p>
              <Button
                variant="default"
                onClick={() => setCreateGroupOpen(true)}
              >
                <Plus size={16} /> Create Group
              </Button>
            </div>
          ) : (
            <>
              {activeTab === "overview" && (
                <OverviewTab groupId={activeGroup.id} />
              )}
              {activeTab === "expenses" && (
                <ExpensesTab groupId={activeGroup.id} />
              )}
              {activeTab === "settle" && <SettleTab groupId={activeGroup.id} />}
              {activeTab === "settlements" && (
                <SettlementsTab groupId={activeGroup.id} />
              )}
            </>
          )}
        </main>
      </div>

      <CreateGroupModal
        isOpen={createGroupOpen}
        onClose={() => setCreateGroupOpen(false)}
        onSuccess={handleCreateGroup}
      />
      <JoinGroupModal
        isOpen={joinGroupOpen}
        onClose={() => setJoinGroupOpen(false)}
        onSuccess={handleJoinGroup}
      />
    </div>
  );
};

export default Dashboard;
